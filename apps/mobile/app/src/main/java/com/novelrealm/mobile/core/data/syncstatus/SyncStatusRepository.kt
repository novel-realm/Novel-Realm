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
 * changes wait, how many the server refused. [signedIn] is false for the signed-out profile, which never syncs.
 */
data class SyncStatus(
    val signedIn: Boolean,
    val lastSyncAt: Long?,
    val pending: Long,
    val refused: Long,
    val failing: Boolean,
)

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
        handler.subscribeToOne { sync_rejectionQueries.countRejections() },
        handler.subscribeToList { sync_statusQueries.getSyncMeta() },
    ) { unsent, refused, meta ->
        val values = meta.associate { it.key to it.value_ }

        SyncStatus(
            signedIn = loop.account != null,
            lastSyncAt = values[MetaKeys.LAST_SYNC_AT]?.toLongOrNull(),
            pending = unsent.pending,
            refused = refused,
            failing = values[MetaKeys.LAST_SYNC_ERROR] != null,
        )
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
