package com.novelrealm.mobile.core.data.syncschedule

import app.cash.sqldelight.async.coroutines.awaitAsOne
import app.cash.sqldelight.async.coroutines.awaitAsOneOrNull
import com.novelrealm.mobile.core.data.syncrun.SyncLoop
import com.novelrealm.mobile.core.data.syncrun.SyncOutcome
import com.novelrealm.mobile.core.database.profile.DatabaseHandler
import com.novelrealm.mobile.core.database.profile.MetaKeys
import com.novelrealm.mobile.core.database.profile.ProfileKey
import com.novelrealm.mobile.core.database.write.DirtySignal
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** How long after a write the push waits for the next one, so that a reading session sends one batch. */
val SYNC_DEBOUNCE = 5.seconds

/** The time a community call waits for the reading progress to reach the server before it goes on without it. */
val SYNC_FLUSH_BUDGET = 1500.milliseconds

private val FOREGROUND_STALENESS = 1.minutes
private val FIRST_BACKOFF = 30.seconds
private val LAST_BACKOFF = 1.hours

/** What the scheduler does once a sync ended, beside scheduling the next one. */
interface SyncHooks {
    /** The sync applied the server's answers: the custom covers it names come down, those waiting go up. */
    suspend fun afterSync(profile: ProfileKey) = Unit
}

/**
 * Every trigger of the sync (plan 2.10.8). A write pushes 5 s after the last one; a finished chapter, the app leaving
 * the screen, the library update, a pull to refresh and the server's `sync` push go at once; the return to the app
 * pulls when the last sync is over a minute old; a job runs every six hours. A community call first flushes what waits,
 * within 1.5 s. A failed sync tries again after 30 s, then twice as long each time up to an hour, and no trigger waits
 * for that try; a 401 stops it until the session comes back. Only the open account profile syncs: the signed-out
 * profile never does.
 */
class SyncScheduler(
    private val work: SyncWork,
    private val loop: SyncLoop,
    private val handler: DatabaseHandler,
    private val scope: CoroutineScope,
    private val hooks: SyncHooks,
    private val clock: () -> Long = System::currentTimeMillis,
) : DirtySignal {

    private val queued = AtomicBoolean(false)
    private var debounce: Job? = null
    private val lock = Any()

    private val account: ProfileKey.Account? get() = loop.account

    override fun dirty() {
        if (account == null) return

        synchronized(lock) {
            debounce?.cancel()
            debounce = scope.launch {
                delay(SYNC_DEBOUNCE)
                requestSync()
            }
        }
    }

    /** A sync now, after the one running: the triggers that must not wait for the debounce. */
    fun requestSync() {
        val profile = account ?: return

        if (queued.compareAndSet(false, true)) work.sync(profile)
    }

    /** The member asked for a sync: what the server refused goes again too, since its rows kept their marks. */
    fun requestMemberSync() {
        if (account == null) return

        scope.launch {
            handler.write { database.sync_rejectionQueries.removeAll() }
            requestSync()
        }
    }

    /** The app came back to the screen: a pull when the last one is over a minute old. */
    fun onForeground() {
        if (account == null) return

        scope.launch {
            val last = handler.await { metaQueries.getValue(MetaKeys.LAST_SYNC_AT).awaitAsOneOrNull() }?.toLongOrNull()

            if (last == null || clock() - last > FOREGROUND_STALENESS.inWholeMilliseconds) requestSync()
        }
    }

    /** The app left the screen: what waits for the debounce goes now, while the process still runs. */
    fun onBackground() {
        val pending = synchronized(lock) { debounce?.isActive == true }

        if (pending) requestSync()
    }

    /**
     * Before a fetch or a write of the community that hides spoilers by the reading progress: the changes waiting go
     * first, within [budget], so that the server knows how far the member read. Past it the call goes on.
     */
    suspend fun flush(budget: Duration = SYNC_FLUSH_BUDGET): Boolean {
        if (account == null) return true

        return withTimeoutOrNull(budget) { !hasPending() || loop.run() == SyncOutcome.Done } ?: false
    }

    /** The profile [profile] opened: its periodic job, and a first sync. */
    fun start(profile: ProfileKey) {
        if (profile !is ProfileKey.Account) return

        queued.set(false)
        work.syncPeriodically(profile)
        requestSync()
    }

    /** The profile [profile] closes: no job of it runs past this call. */
    suspend fun stop(profile: ProfileKey) {
        synchronized(lock) { debounce?.cancel() }
        work.cancel(profile)
        queued.set(false)
    }

    /** The job of a sync of the profile named [profileName]: dropped when another profile is open. */
    suspend fun runJob(profileName: String?, attempt: Int) {
        val profile = account?.takeIf { it.name == profileName } ?: return

        queued.set(false)

        when (loop.run(profile)) {
            SyncOutcome.Done -> hooks.afterSync(profile)
            SyncOutcome.Retry -> work.retry(profile, backoff(attempt).inWholeMilliseconds, attempt + 1)
            // The network layer heard the same 401 first: it ended the session, and the account's file goes with it.
            SyncOutcome.AccountDeleted, SyncOutcome.NotSignedIn, SyncOutcome.Unauthorized, is SyncOutcome.Failed -> Unit
        }
    }

    /** Whether rows wait for a push, those the server refused aside: they would not go. */
    suspend fun hasPending(): Boolean = handler.await { sync_statusQueries.countUnsent().awaitAsOne() }.pending > 0
}

/** The wait before the try after [attempt] failed ones: 30 s, then twice as long each time, at most an hour. */
internal fun backoff(attempt: Int): Duration =
    minOf(FIRST_BACKOFF * (1 shl attempt.coerceIn(0, MAX_DOUBLINGS)), LAST_BACKOFF)

private const val MAX_DOUBLINGS = 7
