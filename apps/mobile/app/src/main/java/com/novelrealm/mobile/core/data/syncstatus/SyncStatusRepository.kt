package com.novelrealm.mobile.core.data.syncstatus

import app.cash.sqldelight.async.coroutines.awaitAsOne
import com.novelrealm.mobile.core.data.synccover.CoverTransfer
import com.novelrealm.mobile.core.data.syncrun.SyncLoop
import com.novelrealm.mobile.core.data.syncschedule.SyncScheduler
import com.novelrealm.mobile.core.database.profile.DatabaseHandler
import com.novelrealm.mobile.core.database.profile.MetaKeys
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withTimeoutOrNull

/** The time the sign-out gives the changes waiting to reach the server. */
private val SIGN_OUT_BUDGET = 5.seconds

/**
 * Where the sync of the open profile stands, for the quiet line of the Settings: when it last succeeded, how many
 * changes wait, what the server refused. [signedIn] is false for the signed-out profile, which never syncs.
 */
data class SyncStatus(
    val signedIn: Boolean,
    val lastSyncAt: Long?,
    val pending: Long,
    val refusals: List<SyncRefusal>,
    val failing: Boolean,
)

/**
 * What the server refused, once per novel whatever it refused of it. [reason] is its code, or its own words for a code
 * the app does not know; [novelId] is null for a category, and [title] too for a setting.
 */
data class SyncRefusal(val title: String?, val reason: String, val novelId: Long?)

/** The changes that never reached the server: those [waiting] for the next push, and those it [refused] to take. */
data class UnsentChanges(val waiting: Long, val refused: Long)

/** The sync as the member sees it: its state, a sync on request, and the flush before a sign-out. */
class SyncStatusRepository(
    private val handler: DatabaseHandler,
    private val loop: SyncLoop,
    private val scheduler: SyncScheduler,
    private val covers: CoverTransfer,
) {

    fun status(): Flow<SyncStatus> = combine(
        handler.subscribeToOne { sync_statusQueries.countUnsent() },
        refusals(),
        handler.subscribeToList { sync_statusQueries.getSyncMeta() },
    ) { unsent, refusals, meta ->
        val values = meta.associate { it.key to it.value_ }

        SyncStatus(
            signedIn = loop.account != null,
            lastSyncAt = values[MetaKeys.LAST_SYNC_AT]?.toLongOrNull(),
            pending = unsent.pending,
            refusals = refusals,
            failing = values[MetaKeys.LAST_SYNC_ERROR] != null,
        )
    }

    private fun refusals(): Flow<List<SyncRefusal>> = combine(
        handler.subscribeToList { sync_rejectionQueries.getRefusedNovels() },
        handler.subscribeToList { sync_rejectionQueries.getRefusedOthers() },
    ) { novels, others ->
        novels.distinctBy { it.id }.map { SyncRefusal(it.remote_title, it.reason, it.id) } +
            others.map { SyncRefusal(it.name, it.reason, null) }.distinct()
    }

    /** A sync now, the member asked for it. */
    fun syncNow() = scheduler.requestMemberSync()

    /**
     * Before a sign-out: the changes waiting go, then the images of the covers chosen here, within 5 s, and those that
     * did not reach the server come back, none when the profile never syncs.
     */
    suspend fun flushBeforeSignOut(): UnsentChanges {
        if (loop.account == null) return UnsentChanges(0, 0)

        withTimeoutOrNull(SIGN_OUT_BUDGET) {
            loop.run()
            covers.upload()
        }

        val unsent = handler.await { sync_statusQueries.countUnsent().awaitAsOne() }

        return UnsentChanges(unsent.pending + covers.countLeftBehind(), unsent.refused)
    }
}
