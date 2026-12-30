package com.novelrealm.mobile.core.data.card.prints.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkRequest
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.novelrealm.mobile.core.data.accountdata.accountJobTag
import kotlinx.coroutines.flow.first

internal class CardWorker private constructor(
    context: Context,
    parameters: WorkerParameters,
    private val sync: suspend (Long) -> Boolean,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result =
        if (sync(inputData.getLong(OWNER, 0))) Result.success() else Result.retry()

    class Factory(private val sync: suspend (Long) -> Boolean) : WorkerFactory() {
        override fun createWorker(appContext: Context, workerClassName: String,
            workerParameters: WorkerParameters): ListenableWorker? =

            if (workerClassName == CardWorker::class.java.name) CardWorker(appContext, workerParameters, sync) else null
    }

    companion object {
        private const val OWNER = "owner"

        // A wall clock correction can push an existing retry beyond its entire backoff interval.
        internal fun resumePolicy(attempt: Int, wait: Long): ExistingWorkPolicy {
            if (attempt <= 0) return ExistingWorkPolicy.KEEP

            val delay = Math.scalb(WorkRequest.DEFAULT_BACKOFF_DELAY_MILLIS.toDouble(), attempt - 1).toLong()
            val maximum = minOf(delay, WorkRequest.MAX_BACKOFF_MILLIS)

            return if (wait > maximum) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP
        }

        suspend fun resume(context: Context, id: Long) {
            val work = WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(name(id)).first()
            val pending = work.firstOrNull { it.state == WorkInfo.State.ENQUEUED }
            val policy = pending?.let {
                resumePolicy(it.runAttemptCount, it.nextScheduleTimeMillis - System.currentTimeMillis())
            } ?: ExistingWorkPolicy.KEEP

            enqueue(context, id, policy)
        }

        private fun name(id: Long) = "cards-$id"

        fun enqueue(context: Context, id: Long, policy: ExistingWorkPolicy = ExistingWorkPolicy.REPLACE) {
            val request = OneTimeWorkRequestBuilder<CardWorker>()
                .setInputData(workDataOf(OWNER to id))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .addTag(accountJobTag(id)).build()

            WorkManager.getInstance(context).enqueueUniqueWork(name(id), policy, request)
        }
    }
}
