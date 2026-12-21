package com.novelrealm.mobile.app.notify.catchup

import android.content.Context
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters

/**
 * Builds the workers of the app with what they need, which WorkManager cannot pass through their constructor; any
 * other class name falls back to the default factory of WorkManager.
 */
class PushWorkerFactory(
    private val catchUp: NotificationCatchUp,
    private val shade: NotificationShade,
) : WorkerFactory() {

    override fun createWorker(
        appContext: Context,
        workerClassName: String,
        workerParameters: WorkerParameters,
    ): ListenableWorker? = when (workerClassName) {
        CatchUpWorker::class.java.name -> CatchUpWorker(appContext, workerParameters, catchUp, shade)
        else -> null
    }
}
