package com.novelrealm.mobile.app.notify.display

import android.app.Notification
import android.content.Context
import android.graphics.Bitmap
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.os.bundleOf
import com.novelrealm.client.model.SocialNoticeResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.download.work.downloadChannels
import com.novelrealm.mobile.core.data.inbox.NoticeKind
import com.novelrealm.mobile.core.data.inbox.noticeKind
import com.novelrealm.mobile.core.data.inbox.publication
import com.novelrealm.mobile.core.data.libraryupdate.notify.libraryUpdateChannels
import com.novelrealm.mobile.core.data.session.AccountKey
import com.novelrealm.mobile.core.data.shade.openAppIntent
import com.novelrealm.mobile.core.data.shade.post
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.date.parseInstant

// Notifications are told apart by their tag, the id of the server, which a Long would overflow as the Int id.
private const val NOTIFICATION_ID = 0

private const val EXTRA_MAY_CHANGE = "novelrealm.may_change"

data class PostedAlert(val id: String, val mayChange: Boolean = false)

/** Once posted, the words of a publication may be edited or veiled, and other people react to the same comment. */
private val SocialNoticeResponse.mayChange: Boolean
    get() = publication || noticeKind == NoticeKind.REACTION

/**
 * Shows the notifications in the shade, each under the id of the server: a push and the catch-up that bring the same
 * notification replace it and only the first rings. Each is dated by its event, which may be long past when the
 * catch-up brings it. They stack in the group of the bell.
 */
class PushNotifier(context: Context, private val account: () -> AccountKey? = { null }) {

    private val appContext: Context = context
    private val manager: NotificationManagerCompat = NotificationManagerCompat.from(appContext)

    suspend fun show(message: PushMessage) = publish(message, renew = false)

    /** A swipe or a sign-out during the image request must still win. */
    private suspend fun publish(message: PushMessage, renew: Boolean) {
        val owner = account()
        val channel = channelOf(message.notice.noticeKind)

        if (!deviceChannels(appContext).allows(channel)) return

        val portrait = appContext.heartPortrait(message.notice)

        synchronized(this) {
            if (account() !== owner || (renew && !needsUpdate(message))) return

            val alert = notificationOf(message, channel, portrait)

            if (manager.post(appContext, NOTIFICATION_ID, alert, message.notice.id))
                manager.postSummary(appContext, AlertGroup.BELL, channel)
        }
    }

    /** Updates of the application are independent of a reader's account. */
    @Synchronized
    fun clearAccount() {
        val channels = downloadChannels + libraryUpdateChannels + PushChannel.entries.map { it.channel }
        val owned = channels.map { it.id }

        manager.activeNotifications.filter { it.notification.channelId in owned }
            .forEach { manager.cancel(it.tag, it.id) }
    }

    private fun key(tag: String?): String? = when {
        tag == null -> null
        tag.toLongOrNull() != null -> "bell-$tag"
        tag.startsWith("bell-") || tag.startsWith("social-") -> tag
        else -> null
    }

    fun posted(): List<PostedAlert> = manager.activeNotifications.mapNotNull { entry ->
        key(entry.tag)?.let { PostedAlert(it, entry.notification.extras.getBoolean(EXTRA_MAY_CHANGE)) }
    }

    /** An edit may veil words already posted. Never bring back an alert the reader swiped away. */
    suspend fun renew(message: PushMessage) {
        if (needsUpdate(message)) publish(message, renew = true)
    }

    private fun needsUpdate(message: PushMessage): Boolean {
        val current = manager.activeNotifications.firstOrNull { key(it.tag) == message.notice.id }?.notification

        return current?.displays(message) == false
    }

    private fun Notification.displays(message: PushMessage): Boolean {
        val text = pushTextOf(message)

        return channelId == channelOf(message.notice.noticeKind).id &&
            extras.getCharSequence(Notification.EXTRA_TITLE) == text.title.resolve(appContext) &&
            extras.getCharSequence(Notification.EXTRA_TEXT) == text.body?.resolve(appContext)
    }

    @Synchronized
    fun dismissRead(ids: Set<String>) = manager.dismissAlerts { key(it.tag) in ids }

    private fun notificationOf(message: PushMessage, channel: PushChannel, portrait: Bitmap?): Notification {
        val text = pushTextOf(message)
        val happenedAt = parseInstant(message.notice.createdAt)?.toEpochMilli() ?: System.currentTimeMillis()

        return NotificationCompat.Builder(appContext, channel.id)
            .setSmallIcon(R.drawable.ic_notification)
            .setLargeIcon(portrait)
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .setWhen(happenedAt)
            .stackedIn(AlertGroup.BELL)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setContentTitle(text.title.resolve(appContext))
            .setContentText(text.body?.resolve(appContext))
            .setContentIntent(openAppIntent(appContext, message.target, message.notice.id))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(channel.publicVersion(appContext))
            .addExtras(bundleOf(EXTRA_MAY_CHANGE to message.notice.mayChange))
            .build()
    }
}

internal fun PushChannel.publicVersion(context: Context): Notification =
    NotificationCompat.Builder(context, id)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle(context.getString(R.string.app_name))
        .setContentText(context.getString(publicText))
        .build()
