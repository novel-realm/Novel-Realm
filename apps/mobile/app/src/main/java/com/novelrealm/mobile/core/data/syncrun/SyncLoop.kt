package com.novelrealm.mobile.core.data.syncrun

import app.cash.sqldelight.async.coroutines.awaitAsOneOrNull
import com.novelrealm.client.model.SyncRequest
import com.novelrealm.client.model.SyncResponse
import com.novelrealm.mobile.core.data.sync.SyncRepository
import com.novelrealm.mobile.core.data.syncapply.SyncResponseApplier
import com.novelrealm.mobile.core.data.syncbatch.BatchHeader
import com.novelrealm.mobile.core.data.syncbatch.InflightBatch
import com.novelrealm.mobile.core.data.syncbatch.SyncCollector
import com.novelrealm.mobile.core.database.profile.DatabaseHandler
import com.novelrealm.mobile.core.database.profile.MetaKeys
import com.novelrealm.mobile.core.database.profile.ProfileDatabase
import com.novelrealm.mobile.core.database.profile.ProfileKey
import com.novelrealm.mobile.core.database.profile.ProfileSession
import com.novelrealm.mobile.core.network.ACCOUNT_DELETED_REASON
import com.novelrealm.mobile.core.network.ApiErrorKind
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.isTransient
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json

/** Where a profile's sync is not done pulling: after a reset of the server, or after a merge into an account. */
const val PULL_FIRST = "pull_first"
const val PULL_AFTER_RESET = "reset"
const val PULL_AFTER_MERGE = "merge"

/** The most batches one sync sends: past it, the next sync goes on, so that one run never holds the worker for long. */
private const val MAX_ROUNDS = 40
private const val HTTP_UNAUTHORIZED = 401

/** How a sync ended, which tells the worker whether to run again. */
sealed interface SyncOutcome {
    data object Done : SyncOutcome
    data object NotSignedIn : SyncOutcome
    data object Retry : SyncOutcome
    data object Unauthorized : SyncOutcome
    data object AccountDeleted : SyncOutcome
    data class Failed(val code: Int?) : SyncOutcome
}

/**
 * One sync of the open account profile (plan 2.10): sends the batch still in flight, or collects a new one, applies the
 * answer, and goes on while the server has more to pull or the profile more to push. A batch is stored before it
 * leaves and dropped once its answer is applied, so that a lost answer sends the same batch again. Runs one at a time:
 * the worker, a flush before a community call and the switch of profile wait for each other.
 */
class SyncLoop(
    private val handler: DatabaseHandler,
    private val profiles: ProfileDatabase,
    private val transport: SyncTransport,
    private val applier: SyncResponseApplier,
    private val json: Json,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    private val mutex = Mutex()
    private val collector = SyncCollector(clock)
    private val repository = SyncRepository(handler)

    /** The account profile open, the only kind that syncs. */
    val account: ProfileKey.Account? get() = profiles.session.value?.key as? ProfileKey.Account

    /** Syncs the open profile, when it is [expected] or [expected] is null. */
    suspend fun run(expected: ProfileKey? = null): SyncOutcome = mutex.withLock {
        val session = profiles.session.value
        val key = session?.key as? ProfileKey.Account

        if (key == null || (expected != null && expected != key)) return@withLock SyncOutcome.NotSignedIn

        rounds(checkNotNull(session), key)
    }

    /** Runs [block] with no sync running: the switch of profile closes the database inside it. */
    suspend fun <T> exclusive(block: suspend () -> T): T = mutex.withLock { block() }

    private suspend fun rounds(session: ProfileSession, key: ProfileKey.Account): SyncOutcome {
        var last = Round(outcome = null, pull = true)
        var count = 0

        while (last.outcome == null && count++ < MAX_ROUNDS) last = round(session, key, last.pull)

        return last.outcome ?: SyncOutcome.Retry
    }

    /** One batch sent and its answer applied, or the end of the sync. */
    private suspend fun round(session: ProfileSession, key: ProfileKey.Account, pull: Boolean): Round {
        if (!profiles.isCurrent(session.generation)) return Round(SyncOutcome.Retry, pull = false)

        val state = SyncMeta.read(handler)
        val batch = state.inflight?.let(::decode) ?: collect(session, key, state, pull)

        return if (batch == null) end() else send(batch, state)
    }

    private suspend fun end(): Round {
        handler.write { database.sync_rejectionQueries.removeRetried() }

        return Round(SyncOutcome.Done, pull = false)
    }

    private suspend fun send(batch: Pair<SyncRequest, InflightBatch>, state: SyncMeta): Round {
        val sentAt = clock()

        return when (val result = transport.send(batch.first)) {
            is ApiResult.Success -> Round(null, applyAnswer(result.data, batch.second, state, sentAt))
            is ApiResult.Error -> Round(failed(result), pull = false)
        }
    }

    private suspend fun collect(
        session: ProfileSession,
        key: ProfileKey.Account,
        state: SyncMeta,
        pull: Boolean,
    ): Pair<SyncRequest, InflightBatch>? {
        val header = BatchHeader(key.accountId, session.deviceId, state.cursor, state.lastBatchId)
        val collected = handler.await { collector.collect(this, header, pushing = state.pullFirst == null) }

        if (!pull && collected.sent.isEmpty) return null

        val text = json.encodeToString(SyncRequest.serializer(), collected.request)
        val inflight = InflightBatch(collected.request.batchId.toString(), text, collected.sent)

        handler.write {
            val stored = json.encodeToString(InflightBatch.serializer(), inflight)

            database.metaQueries.setValue(MetaKeys.INFLIGHT_BATCH, stored)
        }

        return collected.request to inflight
    }

    private fun decode(inflight: InflightBatch): Pair<SyncRequest, InflightBatch> =
        json.decodeFromString(SyncRequest.serializer(), inflight.request) to inflight

    /** Applies an answer; true when the server has more to pull, or the pull before a push just ended. */
    private suspend fun applyAnswer(
        response: SyncResponse,
        batch: InflightBatch,
        state: SyncMeta,
        sentAt: Long,
    ): Boolean {
        if (response.reset) {
            SyncMeta.reset(handler)

            return true
        }

        val refused = SyncAnswers.storeRejections(handler, response, batch.sent, clock())
        val accepted = batch.sent.without(refused)
        val pullEnded = state.pullFirst?.takeUnless { response.more }

        SyncAnswers.clampClock(handler, response)
        applier.apply(response, accepted)
        SyncAnswers.forgetRejections(handler, response, accepted, refused)
        SyncAnswers.finish(handler, response, sentAt, clock())

        if (pullEnded == PULL_AFTER_RESET) applier.followReset()

        val joined = pullEnded?.let { SyncAnswers.endPullFirst(handler, repository, it) }

        applier.followMerges(SyncAnswers.categoryMergesOf(response) + joined.orEmpty())

        return response.more || pullEnded != null
    }

    private suspend fun failed(error: ApiResult.Error): SyncOutcome {
        val unauthorized = error.code == HTTP_UNAUTHORIZED
        val keepsBatch = unauthorized || error.isTransient || error.kind == ApiErrorKind.Decode

        if (error.reason == ACCOUNT_DELETED_REASON) return SyncOutcome.AccountDeleted

        SyncMeta.recordError(handler, error.code?.toString() ?: error.kind.name, dropBatch = !keepsBatch)

        return when {
            unauthorized -> SyncOutcome.Unauthorized
            keepsBatch -> SyncOutcome.Retry
            else -> SyncOutcome.Failed(error.code)
        }
    }
}

/** What a profile's `meta` holds of its sync. */
internal class SyncMeta(
    val cursor: String?,
    val lastBatchId: String?,
    val inflight: InflightBatch?,
    val pullFirst: String?,
) {
    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        suspend fun read(handler: DatabaseHandler): SyncMeta = handler.await {
            val meta = metaQueries

            SyncMeta(
                cursor = meta.getValue(MetaKeys.SYNC_CURSOR).awaitAsOneOrNull(),
                lastBatchId = meta.getValue(MetaKeys.LAST_BATCH_ID).awaitAsOneOrNull(),
                inflight = meta.getValue(MetaKeys.INFLIGHT_BATCH).awaitAsOneOrNull()?.let {
                    runCatching { json.decodeFromString(InflightBatch.serializer(), it) }.getOrNull()
                },
                pullFirst = meta.getValue(PULL_FIRST).awaitAsOneOrNull(),
            )
        }

        /** The server lost what it acknowledged: the device pulls from the start, then sends every row again. */
        suspend fun reset(handler: DatabaseHandler) = handler.write {
            database.metaQueries.removeValue(MetaKeys.SYNC_CURSOR)
            database.metaQueries.removeValue(MetaKeys.LAST_BATCH_ID)
            database.metaQueries.removeValue(MetaKeys.INFLIGHT_BATCH)
            database.metaQueries.setValue(PULL_FIRST, PULL_AFTER_RESET)
        }

        /** A refused batch is dropped: its rows keep their mark and go in the next one. */
        suspend fun recordError(handler: DatabaseHandler, error: String, dropBatch: Boolean) = handler.write {
            database.metaQueries.setValue(MetaKeys.LAST_SYNC_ERROR, error)

            if (dropBatch) database.metaQueries.removeValue(MetaKeys.INFLIGHT_BATCH)
        }
    }
}

/** Where a sync stands after a round: its [outcome] once it ended, else whether the next round pulls. */
private class Round(val outcome: SyncOutcome?, val pull: Boolean)
