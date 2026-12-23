package com.novelrealm.mobile.core.data.messagework

import android.content.Context
import android.os.Build
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.novelrealm.mobile.core.data.accountdata.accountJobTag
import java.util.concurrent.TimeUnit

/** Sends the messages an account left waiting as soon as the phone has a network, the app closed or not. */
internal interface MessageWork {
    /** Asks for it now, in place of a work of [account] in the middle of a pause. */
    fun renew(account: Long)

    /** Asks for it unless a work of [account] is already there, which goes on as it is. */
    fun ensure(account: Long)
}

/** One work per account, which names it: it sends nothing once another account is signed in. */
internal class WorkManagerMessageWork(context: Context) : MessageWork {
    private val workManager by lazy { WorkManager.getInstance(context.applicationContext) }
    private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    override fun renew(account: Long) = enqueue(account, ExistingWorkPolicy.REPLACE)

    override fun ensure(account: Long) = enqueue(account, ExistingWorkPolicy.KEEP)

    private fun enqueue(account: Long, policy: ExistingWorkPolicy) {
        val request = OneTimeWorkRequestBuilder<MessageWorker>()
            .setConstraints(online)
            .setInputData(workDataOf(MessageWorker.KEY_ACCOUNT to account))
            .setBackoffCriteria(BackoffPolicy.LINEAR, 1, TimeUnit.MINUTES)
            .addTag(accountJobTag(account))

        // Before Android 12 an expedited work needs a notification of its own.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            request.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
        }

        workManager.enqueueUniqueWork("messages-$account", policy, request.build())
    }
}
