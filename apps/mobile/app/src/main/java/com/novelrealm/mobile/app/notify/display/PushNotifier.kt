package com.novelrealm.mobile.app.notify.display

import android.app.Notification
import android.content.Context
import android.os.Bundle
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.os.bundleOf
import com.novelrealm.client.model.SocialNoticeResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.download.work.downloadChannels
import com.novelrealm.mobile.core.data.inbox.noticeKind
import com.novelrealm.mobile.core.data.libraryupdate.notify.libraryUpdateChannels
import com.novelrealm.mobile.core.data.shade.openAppIntent
import com.novelrealm.mobile.core.data.shade.post
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.date.parseInstant

// Notifications are told apart by their tag, the id of the server, which a Long would overflow as the Int id.
private const val NOTIFICATION_ID = 0

private const val EXTRA_PEOPLE = "novelrealm.people"
private const val EXTRA_ACTOR = "novelrealm.actor"

/** The kinds whose line several people share: those it counts, and the one it names, change after it was posted. */
private val SHARED_CHANNELS = setOf(PushChannel.REACTIONS, PushChannel.POST_LIKE)

/** An alert in the shade: its notice and, when people share that line, how many it counts and the one it names. */
data class PostedAlert(val id: String, val people: Int = 0, val actorId: Long? = null)

/**
 * Shows the notifications in the shade, each under the id of the server: a push and the catch-up that bring the same
 * notification replace it and only the first rings. Each is dated by its event, which may be long past when the
 * catch-up brings it. They stack in the group of the bell.
 */
class PushNotifier(context: Context) {

    private val appContext: Context = context
    private val manager: NotificationManagerCompat = NotificationManagerCompat.from(appContext)

    @Synchronized
    fun show(message: PushMessage) {
        val channel = channelOf(message.notice.noticeKind)

        if (!deviceChannels(appContext).allows(channel)) return

        val posted = manager.post(appContext, NOTIFICATION_ID, notificationOf(message, channel), message.notice.id)

        if (posted) manager.postSummary(appContext, AlertGroup.BELL, channel)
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

    fun posted(): List<PostedAlert> = manager.activeNotifications.mapNotNull { entry ->
        val people = entry.notification.extras.takeIf { it.containsKey(EXTRA_PEOPLE) }

        key(entry.tag)?.let { PostedAlert(it, people?.getInt(EXTRA_PEOPLE) ?: 0, people?.getLong(EXTRA_ACTOR)) }
    }

    /** Writes an alert again under the people who remain, without a sound, unless the reader swiped it meanwhile. */
    @Synchronized
    fun renew(message: PushMessage) {
        if (posted().any { it.id == message.notice.id }) show(message)
    }

    @Synchronized
    fun dismissRead(ids: Set<String>) = manager.dismissAlerts { key(it.tag) in ids }

    private fun notificationOf(message: PushMessage, channel: PushChannel): Notification {
        val text = pushTextOf(message)
        val happenedAt = parseInstant(message.notice.createdAt)?.toEpochMilli() ?: System.currentTimeMillis()

        return NotificationCompat.Builder(appContext, channel.id)
            .setSmallIcon(R.drawable.ic_notification)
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
            .addExtras(peopleOf(message.notice, channel))
            .build()
    }

    private fun peopleOf(notice: SocialNoticeResponse, channel: PushChannel): Bundle =
        if (channel in SHARED_CHANNELS) bundleOf(EXTRA_PEOPLE to notice.eventCount, EXTRA_ACTOR to notice.actorId)
        else Bundle.EMPTY
}

internal fun PushChannel.publicVersion(context: Context): Notification =
    NotificationCompat.Builder(context, id)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle(context.getString(R.string.app_name))
        .setContentText(context.getString(publicText))
        .build()
