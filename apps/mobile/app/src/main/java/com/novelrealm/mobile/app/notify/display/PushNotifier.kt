package com.novelrealm.mobile.app.notify.display

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.download.work.downloadChannels
import com.novelrealm.mobile.core.data.libraryupdate.notify.libraryUpdateChannels
import com.novelrealm.mobile.core.designsystem.text.resolve

private const val SUMMARY_TAG_PREFIX = "summary:"

// Notifications are told apart by their tag, the id of the server, which a Long would overflow as the Int id.
private const val NOTIFICATION_ID = 0

/**
 * Shows the notifications in the shade, each under the id of the server: a push and the catch-up that bring the same
 * notification replace it and only the first rings. Android groups entries itself. Extra summaries can evict
 * individual alerts on devices that limit the number of notifications per application.
 */
class PushNotifier(context: Context) {

    private val appContext: Context = context
    private val manager: NotificationManagerCompat = NotificationManagerCompat.from(appContext)

    @Synchronized
    fun show(message: PushMessage) {
        val refused = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED

        if (refused) return

        val channel = channelOf(message.notice.kind)
        val channels = deviceChannels(appContext)

        if (!channels.allows(channel)) return

        val key = message.notice.id
        manager.notify(key, NOTIFICATION_ID, notificationOf(message, channel))
    }

    /** Updates of the application are independent of a reader's account. */
    @Synchronized
    fun clearAccount() {
        val owned = downloadChannels + libraryUpdateChannels + PushChannel.entries.map { it.id }

        manager.activeNotifications.filter { it.notification.channelId in owned }
            .forEach { manager.cancel(it.tag, it.id) }
    }

    private fun key(tag: String?): String? = when {
        tag == null -> null
        tag.toLongOrNull() != null -> "bell-$tag"
        tag.startsWith("bell-") || tag.startsWith("social-") -> tag
        else -> null
    }

    fun postedIds(): List<String> = manager.activeNotifications.mapNotNull { key(it.tag) }

    @Synchronized
    fun dismissRead(ids: Set<String>) {
        val active = manager.activeNotifications
        // Keep summaries from earlier releases until their last child disappears.
        val remainingGroups = active.filter { entry ->
            key(entry.tag)?.let { it !in ids } == true
        }.map { it.notification.group }.toSet()

        active.filter { key(it.tag) in ids }.forEach { manager.cancel(it.tag, it.id) }
        active.filter { it.tag?.startsWith(SUMMARY_TAG_PREFIX) == true && it.notification.group !in remainingGroups }
            .forEach { manager.cancel(it.tag, it.id) }
    }

    private fun notificationOf(message: PushMessage, channel: PushChannel): Notification {
        val text = pushTextOf(message)

        return NotificationCompat.Builder(appContext, channel.id)
            .setSmallIcon(R.drawable.ic_notification)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setContentTitle(text.title.resolve(appContext))
            .setContentText(text.body?.resolve(appContext))
            .setContentIntent(openIntent(message.target))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(channel.publicVersion(appContext))
            .build()
    }

    // One request code per notification keeps their intents apart.
    private fun openIntent(target: PushTarget): PendingIntent? =
        openAppIntent(appContext, target, target.noticeKey?.hashCode() ?: target.notificationId.hashCode())
}

internal fun PushChannel.publicVersion(context: Context): Notification =
    NotificationCompat.Builder(context, id)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle(context.getString(R.string.app_name))
        .setContentText(context.getString(publicText))
        .build()
