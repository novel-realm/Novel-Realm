package com.novelrealm.mobile.app.notify.display

import android.content.Context
import android.service.notification.StatusBarNotification
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.shade.AlertPlace
import com.novelrealm.mobile.core.data.shade.openAppIntent
import com.novelrealm.mobile.core.data.shade.post

private const val SUMMARY_TAG_PREFIX = "summary:"
private const val SUMMARY_ID = 0

/**
 * The alerts stacked under one entry of the shade, whose tap opens [place]. Android bundles alerts left without a
 * summary by itself, and the tap on its own bundle only brings the app back where it was. One summary per group, never
 * per channel: each takes one of the notifications Android allows an app.
 */
internal enum class AlertGroup(val key: String, val place: AlertPlace, @StringRes val title: Int) {
    BELL("bell", AlertPlace.Bell, R.string.inbox_overview_title),
    MESSAGES("messages", AlertPlace.Messages, R.string.messages_mailbox_title),
}

/** Only the alerts of the group ring, never its summary. */
internal fun NotificationCompat.Builder.stackedIn(group: AlertGroup): NotificationCompat.Builder =
    setGroup(group.key).setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)

/** The summary of [group], posted with each of its alerts, on the [channel] that one rings on. */
internal fun NotificationManagerCompat.postSummary(context: Context, group: AlertGroup, channel: PushChannel) {
    val summary = NotificationCompat.Builder(context, channel.id)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle(context.getString(group.title))
        .setContentIntent(openAppIntent(context, group.place))
        .stackedIn(group)
        .setGroupSummary(true)
        .setAutoCancel(true)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .build()

    post(context, SUMMARY_ID, summary, SUMMARY_TAG_PREFIX + group.key)
}

/** Takes the alerts [gone] away, and each summary left without any. */
internal fun NotificationManagerCompat.dismissAlerts(gone: (StatusBarNotification) -> Boolean) {
    val (summaries, alerts) = activeNotifications.partition { it.tag?.startsWith(SUMMARY_TAG_PREFIX) == true }
    val (dismissed, kept) = alerts.partition(gone)
    val stacked = kept.map { it.notification.group }

    (dismissed + summaries.filter { it.notification.group !in stacked }).forEach { cancel(it.tag, it.id) }
}
