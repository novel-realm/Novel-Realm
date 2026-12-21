package com.novelrealm.mobile.app.notify.catchup

import android.content.Context
import android.os.Build
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailabilityLight
import java.util.concurrent.TimeUnit

private const val CATCH_UP_WORK = "notification-catch-up"
private const val URGENT_CATCH_UP_WORK = "notification-catch-up-urgent"
private const val DIRECT_WORK = "direct-alerts"
internal const val URGENT_DIRECT_WORK = "direct-alerts-urgent"
private const val SHADE_WORK = "notification-shade"
private const val OPENED_PUSH_WORK = "notification-opened"
private const val POLLING_WORK = "notification-polling"
private const val POLLING_MINUTES = 30L

/** Asks WorkManager for the catch-up, once or every half hour, on a network. */
class PushScheduler(context: Context) {

    private val appContext: Context = context

    private val online: Constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    /** Replace pending hints in a burst. The durable cursor only advances after each row. */
    fun catchUp(after: Long?, urgent: Boolean = false) {
        val input = Data.Builder().apply { after?.let { putLong(CatchUpWorker.KEY_AFTER, it) } }.build()
        enqueue(if (urgent) URGENT_CATCH_UP_WORK else CATCH_UP_WORK, input, urgent)
    }

    /** A newer read signal invalidates even a shade check already in flight. */
    fun reconcileShade() {
        enqueue(SHADE_WORK, Data.Builder().putBoolean(CatchUpWorker.KEY_SHADE_ONLY, true).build())
    }

    /** A routine refresh must not cancel an expedited delivery that is still in flight. */
    fun direct(urgent: Boolean = false) {
        val name = if (urgent) URGENT_DIRECT_WORK else DIRECT_WORK

        enqueue(name, Data.Builder().putBoolean(CatchUpWorker.KEY_DIRECT_ONLY, true).build(), urgent)
    }

    private fun enqueue(name: String, input: Data, urgent: Boolean = false) {
        val request = OneTimeWorkRequestBuilder<CatchUpWorker>().setConstraints(online).setInputData(input)

        if (urgent && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            request.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
        }

        WorkManager.getInstance(appContext).enqueueUniqueWork(name, ExistingWorkPolicy.REPLACE, request.build())
    }

    /** The polling runs only while signed in, on a phone that no push reaches: one without Google Play services. */
    fun followSession(signedIn: Boolean) {
        val workManager = WorkManager.getInstance(appContext)

        if (signedIn && !hasPlayServices()) {
            val request = PeriodicWorkRequestBuilder<CatchUpWorker>(POLLING_MINUTES, TimeUnit.MINUTES)
                .setConstraints(online)
                .build()

            workManager.enqueueUniquePeriodicWork(POLLING_WORK, ExistingPeriodicWorkPolicy.KEEP, request)
        } else {
            workManager.cancelUniqueWork(POLLING_WORK)
        }

        if (!signedIn) {
            workManager.cancelUniqueWork(CATCH_UP_WORK)
            workManager.cancelUniqueWork(URGENT_CATCH_UP_WORK)
            workManager.cancelUniqueWork(SHADE_WORK)
            workManager.cancelUniqueWork(DIRECT_WORK)
            workManager.cancelUniqueWork(URGENT_DIRECT_WORK)
            workManager.cancelAllWorkByTag(OPENED_PUSH_WORK)
        }
    }

    private fun hasPlayServices(): Boolean =
        GoogleApiAvailabilityLight.getInstance().isGooglePlayServicesAvailable(appContext) == ConnectionResult.SUCCESS
}
