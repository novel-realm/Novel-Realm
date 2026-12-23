package com.novelrealm.mobile.core.data.link

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.novelrealm.mobile.core.data.linkreport.LinkLane
import com.novelrealm.mobile.core.data.syncschedule.profileJobTag
import com.novelrealm.mobile.core.database.profile.DatabaseHandler
import com.novelrealm.mobile.core.database.profile.ProfileClosedException
import com.novelrealm.mobile.core.database.profile.ProfileKey
import java.util.concurrent.TimeUnit
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private const val LOG_TAG = "LinkWorker"

/**
 * A run of the lane of [profile] after [delay], and how it meets a run of the same kind already asked; an [expedited]
 * run starts at once, for a member who waits on it, while the device's quota allows.
 */
internal class LaneRun(val profile: String, val delay: Duration, val policy: ExistingWorkPolicy,
    val expedited: Boolean = false)

/** How the lane is asked to run for a profile: at once, expedited when a member waits on it. */
fun interface LaneSchedule {
    fun schedule(profile: String, expedited: Boolean)
}

/** Who the link lane works for: a signed-in member, and the profile open. */
class LinkSession(private val handler: DatabaseHandler, private val signedIn: StateFlow<Boolean>) {

    fun signedIn(): Boolean = signedIn.value

    suspend fun profile(): String = handler.session().key.name

    /** Runs [block] when [profile] is the one open, and never past its closing: see [DatabaseHandler.onProfileOpen]. */
    suspend fun during(profile: String?, block: suspend (String) -> Unit) = handler.onProfileOpen { open ->
        if (open.name == profile) block(profile)
    }

    /**
     * The name of each account's profile as it opens while a member is signed in: after a sign-in, once the switch
     * opened the account's database, and at each start of the app signed in.
     */
    fun accountsOpened(): Flow<String> =
        combine(handler.sessions, signedIn) { session, signed ->
            session?.key?.takeIf { signed && it is ProfileKey.Account }
        }
            .distinctUntilChanged()
            .filterNotNull()
            .map { it.name }
}

/**
 * Asks the link lane for a novel's server ids, and wakes it when a member is signed in: expedited for the reasons a
 * member waits on, and once an account opens for the library novels the server has not named.
 */
class LinkRequests(
    private val jobs: LinkJobRepository,
    private val session: LinkSession,
    private val lane: LaneSchedule,
    private val clock: Clock = Clock.System,
) {

    suspend fun request(novelId: Long, reason: LinkReason) {
        jobs.enqueue(novelId, reason, clock.now())
        wake(reason.expedited)
    }

    suspend fun wake(expedited: Boolean) {
        if (session.signedIn()) lane.schedule(session.profile(), expedited)
    }

    /**
     * Each time an account's profile opens signed in, asks for the ids of the library novels that have none, whatever
     * lost their request, then wakes the lane if a job waits there.
     */
    fun followSignIn(scope: CoroutineScope) {
        scope.launch {
            session.accountsOpened().collect { profile ->
                jobs.enqueueUnlinkedLibrary(clock.now())

                if (jobs.nextAt() != null) lane.schedule(profile, expedited = false)
            }
        }
    }
}

/**
 * The work of the link lane, one per profile: it drains the novels whose time has come while the profile it was asked
 * for stays open and a member signed in, then sleeps until the next one is due. A job of another profile is dropped,
 * and a switch of profile cancels the work: the novels wait in the database of theirs, which wakes the lane again.
 */
class LinkWorker private constructor(
    context: Context,
    parameters: WorkerParameters,
    private val lane: LinkLane,
    private val session: LinkSession,
) : CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result {
        if (!session.signedIn()) return Result.success()

        try {
            session.during(inputData.getString(KEY_PROFILE)) { profile -> drain(profile) }
        } catch (_: ProfileClosedException) {
            Log.i(LOG_TAG, "The profile closed while the lane read a site")
        }

        return Result.success()
    }

    private suspend fun drain(profile: String) {
        lane.drain()
        lane.nextAt()?.let { next ->
            // The run that sleeps until the next job queues behind itself, rather than cancelling itself
            val policy = if (inputData.getBoolean(KEY_LATER, false)) {
                ExistingWorkPolicy.APPEND_OR_REPLACE
            } else {
                ExistingWorkPolicy.REPLACE
            }

            enqueue(applicationContext, LaneRun(profile, maxOf(next - Clock.System.now(), SHORTEST_SLEEP), policy))
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = linkLaneForeground(applicationContext)

    class Factory internal constructor(private val lane: LinkLane, private val session: LinkSession) :
        WorkerFactory() {
        override fun createWorker(appContext: Context, workerClassName: String,
            workerParameters: WorkerParameters): ListenableWorker? =

            if (workerClassName == LinkWorker::class.java.name) {
                LinkWorker(appContext, workerParameters, lane, session)
            } else {
                null
            }
    }

    companion object {
        private const val KEY_PROFILE = "profile"
        private const val KEY_LATER = "later"
        private val SHORTEST_SLEEP = 1.seconds

        /**
         * Runs the lane of [profile] at once, once connected, or joins the run already asked. An [expedited] run, as
         * Mihon's jobs a member waits on, goes before the device's deferred work while its quota lasts, then runs as
         * ordinary work; before Android 12 it runs as a foreground service with [linkLaneForeground]'s notification.
         */
        fun schedule(context: Context, profile: String, expedited: Boolean) =
            enqueue(context, LaneRun(profile, Duration.ZERO, ExistingWorkPolicy.KEEP, expedited))

        /** The request of [run]: a delayed run is never expedited, which Android refuses. */
        internal fun request(run: LaneRun): OneTimeWorkRequest {
            val later = run.delay.isPositive()
            val builder = OneTimeWorkRequestBuilder<LinkWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setInputData(workDataOf(KEY_PROFILE to run.profile, KEY_LATER to later))
                .setInitialDelay(run.delay.inWholeMilliseconds.coerceAtLeast(0), TimeUnit.MILLISECONDS)
                .addTag(profileJobTag(run.profile))

            if (run.expedited && !later) builder.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)

            return builder.build()
        }

        private fun enqueue(context: Context, run: LaneRun) {
            val later = run.delay.isPositive()
            val name = if (later) "link-lane-later-${run.profile}" else "link-lane-${run.profile}"

            WorkManager.getInstance(context).enqueueUniqueWork(name, if (later) run.policy else
                ExistingWorkPolicy.KEEP, request(run))
        }
    }
}
