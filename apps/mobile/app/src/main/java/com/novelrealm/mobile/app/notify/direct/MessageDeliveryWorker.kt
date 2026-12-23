package com.novelrealm.mobile.app.notify.direct

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.novelrealm.mobile.core.data.accountdata.accountJobTag
import com.novelrealm.mobile.core.data.messages.ConversationRepository
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.network.WriteFate
import com.novelrealm.mobile.core.network.writeFate

/**
 * Tells the server a message reached this device, for the account the push named: a failure for now, by [writeFate],
 * tries again later; signed out, the receipt waits for the session; under another account, it is dropped.
 */
class MessageDeliveryWorker private constructor(context: Context, params: WorkerParameters,
    private val session: SessionStore, private val conversations: ConversationRepository,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val account = inputData.getLong("account", 0)
        val later = when {
            !session.isAuthenticated.value -> true
            session.userId() != account -> false
            else -> conversations.delivered(inputData.getLong("conversation", 0), inputData.getLong("message", 0))
                .writeFate == WriteFate.Later
        }

        return if (later) Result.retry() else Result.success()
    }

    internal class Factory(private val session: SessionStore, private val conversations: ConversationRepository) :
        WorkerFactory() {
        override fun createWorker(appContext: Context, workerClassName: String,
            workerParameters: WorkerParameters): ListenableWorker? =

            if (workerClassName == MessageDeliveryWorker::class.java.name) {
                MessageDeliveryWorker(appContext, workerParameters, session, conversations)
            } else null
    }

    companion object {
        internal fun enqueue(context: Context, push: DirectPush) {
            val work = OneTimeWorkRequestBuilder<MessageDeliveryWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .addTag(accountJobTag(push.recipientId))
                .setInputData(workDataOf("account" to push.recipientId, "conversation" to push.conversationId,
                    "message" to push.messageId))
                .build()
            WorkManager.getInstance(context).enqueue(work)
        }
    }
}
