package com.novelrealm.mobile.core.data.messagework

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters

/** Has [deliver] send the messages of the account it names, and comes back later while some still wait. */
class MessageWorker private constructor(context: Context, params: WorkerParameters,
    private val deliver: suspend (account: Long) -> Boolean) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result =
        if (deliver(inputData.getLong(KEY_ACCOUNT, 0))) Result.success() else Result.retry()

    internal class Factory(private val deliver: suspend (account: Long) -> Boolean) : WorkerFactory() {
        override fun createWorker(appContext: Context, workerClassName: String,
            workerParameters: WorkerParameters): ListenableWorker? = when (workerClassName) {
            MessageWorker::class.java.name -> MessageWorker(appContext, workerParameters, deliver)
            else -> null
        }
    }

    internal companion object {
        const val KEY_ACCOUNT = "account"
    }
}
