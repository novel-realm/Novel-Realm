package com.novelrealm.mobile.core.data.syncrun

import app.cash.sqldelight.async.coroutines.awaitAsList
import com.novelrealm.client.model.SyncEntity
import com.novelrealm.client.model.SyncRejection
import com.novelrealm.client.model.SyncRejectionKind
import com.novelrealm.client.model.SyncResponse
import com.novelrealm.mobile.core.data.sync.SyncRepository
import com.novelrealm.mobile.core.data.sync.MergedCategory
import com.novelrealm.mobile.core.data.sync.joinCategoriesByName
import com.novelrealm.mobile.core.data.sync.mergeCategory
import com.novelrealm.mobile.core.data.syncbatch.RejectedEntity
import com.novelrealm.mobile.core.data.syncbatch.SentRows
import com.novelrealm.mobile.core.data.syncbatch.chapterKey
import com.novelrealm.mobile.core.data.syncbatch.novelKey
import com.novelrealm.mobile.core.database.profile.DatabaseHandler
import com.novelrealm.mobile.core.database.profile.MetaKeys

/** What an answer changes beside the rows it names: the refusals, the merges, the cursor and the clock. */
internal object SyncAnswers {

    /** Stores what the server refused, at the version sent, and returns the refused rows by entity and natural key. */
    suspend fun storeRejections(
        handler: DatabaseHandler,
        response: SyncResponse,
        sent: SentRows,
        now: Long,
    ): Set<Pair<String, String>> {
        val refused = response.rejected.mapNotNull { rejection -> keyOf(rejection)?.let { rejection to it } }

        if (refused.isEmpty()) return emptySet()

        handler.write {
            refused.forEach { (rejection, key) ->
                val version = sent.versionOf(key.first, key.second) ?: return@forEach

                database.sync_rejectionQueries.upsert(key.first, key.second, reasonOf(rejection),
                    rejection.retryable, version, now)
            }
        }

        return refused.map { it.second }.toSet()
    }

    /**
     * The [accepted] rows, and those the answer holds a state of, are refused no more: the server spoke of an earlier
     * value. A value pulled from another device leaves the version of its row as it was, so that the refusal of that
     * version would hold the row back whatever the other device corrected. The rows this answer [refused] stay so.
     */
    suspend fun forgetRejections(
        handler: DatabaseHandler,
        response: SyncResponse,
        accepted: SentRows,
        refused: Set<Pair<String, String>>,
    ) {
        val held = handler.await { sync_rejectionQueries.getRejections().awaitAsList() }

        if (held.isEmpty()) return

        val named = keysOf(response) - refused
        val settled = held.filter {
            (it.entity to it.entity_key) in named || accepted.versionOf(it.entity, it.entity_key) != null
        }

        handler.write { settled.forEach { database.sync_rejectionQueries.remove(it.entity, it.entity_key) } }
    }

    /**
     * A stamp the server lowered brings the clock back to the server's time, before the answer applies: the stamps of
     * other devices it carries then move the clock past them again, so the next edit of such a value wins.
     */
    suspend fun clampClock(handler: DatabaseHandler, response: SyncResponse) {
        if (response.clamped.isNotEmpty()) handler.session().hlc.clamp(response.serverTime)
    }

    /**
     * The answer is applied: the merges of works and categories follow, then the cursor and the batch the server
     * acknowledged, and the clock, which the server's time corrects.
     */
    suspend fun finish(handler: DatabaseHandler, response: SyncResponse, sentAt: Long, receivedAt: Long) {
        val hlc = handler.session().hlc

        hlc.onServerTime(response.serverTime, (sentAt + receivedAt) / 2)

        handler.write {
            response.merges.forEach { database.novel_linkQueries.remapServerNovel(it.kept, it.absorbed) }
            categoryMergesOf(response).forEach { mergeCategory(it, response.serverTime) }

            val meta = database.metaQueries
            val clock = hlc.state()

            meta.setValue(MetaKeys.SYNC_CURSOR, response.cursor)
            meta.setValue(MetaKeys.LAST_BATCH_ID, response.appliedBatch.toString())
            meta.removeValue(MetaKeys.INFLIGHT_BATCH)
            meta.setValue(MetaKeys.LAST_SYNC_AT, receivedAt.toString())
            meta.removeValue(MetaKeys.LAST_SYNC_ERROR)
            meta.setValue(MetaKeys.LAST_HLC, clock.last.toString())
            meta.setValue(MetaKeys.SERVER_CLOCK_OFFSET_MS, clock.serverOffsetMillis.toString())
        }
    }

    /**
     * The pull before a push ended. After a merge into an account, a category made signed out joins the account's of
     * the same name, which it returns; after a reset of the server, every row holding a stamp goes again.
     */
    suspend fun endPullFirst(handler: DatabaseHandler, repository: SyncRepository, reason: String):
        List<MergedCategory> {
        if (reason == PULL_AFTER_RESET) repository.markStampedDirty()

        return handler.write {
            val joined = if (reason == PULL_AFTER_MERGE) joinCategoriesByName() else emptyList()

            database.metaQueries.removeValue(PULL_FIRST)

            joined
        }
    }

    /** The categories the server made one with another of the same name. */
    fun categoryMergesOf(response: SyncResponse): List<MergedCategory> =
        response.categoryMerges.map { MergedCategory(it.absorbed.toString(), it.kept.toString()) }

    /** The rows an answer holds the state of, by entity and natural key as `sync_rejection` names them. */
    private fun keysOf(response: SyncResponse): Set<Pair<String, String>> = buildSet {
        response.novels.forEach { novel ->
            add(RejectedEntity.NOVEL to novelKey(novel.source, novel.url))
            novel.chapters.forEach { add(RejectedEntity.CHAPTER to chapterKey(novel.source, novel.url, it.url)) }
        }

        response.categories.forEach { add(RejectedEntity.CATEGORY to it.uuid.toString()) }
        response.preferences.forEach { add(RejectedEntity.PREFERENCE to it.key) }
        response.historyClears.forEach { add(RejectedEntity.HISTORY_CLEAR to it.scope) }
    }

    /** The code, which the app words in the language it shows, or the server's words for one it does not know. */
    private fun reasonOf(rejection: SyncRejection): String = when (val reason = rejection.reason) {
        SyncRejectionKind.UNKNOWN_DEFAULT_OPEN_API -> rejection.message
        else -> reason.value
    }

    private fun keyOf(rejection: SyncRejection): Pair<String, String>? = when (rejection.entity) {
        SyncEntity.NOVEL -> pairOf(RejectedEntity.NOVEL, rejection.source, rejection.url) { source, url ->
            novelKey(source, url)
        }
        SyncEntity.CHAPTER -> pairOf(RejectedEntity.CHAPTER, rejection.source, rejection.url) { source, url ->
            rejection.chapterUrl?.let { chapterKey(source, url, it) }
        }
        SyncEntity.CATEGORY -> rejection.categoryUuid?.let { RejectedEntity.CATEGORY to it.toString() }
        SyncEntity.PREFERENCE -> rejection.preferenceKey?.let { RejectedEntity.PREFERENCE to it }
        SyncEntity.HISTORY_CLEAR ->
            pairOf(RejectedEntity.HISTORY_CLEAR, rejection.source, rejection.url) { source, url ->
                novelKey(source, url)
            }
        SyncEntity.UNKNOWN_DEFAULT_OPEN_API -> null
    }

    private fun pairOf(
        entity: String,
        source: String?,
        url: String?,
        key: (String, String) -> String?,
    ): Pair<String, String>? = if (source == null || url == null) null else key(source, url)?.let { entity to it }
}
