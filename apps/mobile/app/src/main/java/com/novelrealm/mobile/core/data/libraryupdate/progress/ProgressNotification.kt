package com.novelrealm.mobile.core.data.libraryupdate.progress

import android.app.Notification
import android.content.Context
import androidx.core.app.NotificationCompat
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.libraryupdate.notify.LibraryUpdateReceiver
import com.novelrealm.mobile.core.data.shade.ShadeChannel
import com.novelrealm.mobile.core.data.shade.chop
import java.math.RoundingMode
import java.text.NumberFormat

private const val TITLE_LENGTH = 40

/** Only the private version may include a current title. The public version has counts alone. */
internal class ProgressNotification(private val context: Context) {
    fun preparing(): Notification = builder()
        .setContentTitle(context.getString(R.string.library_progress_preparing))
        .setProgress(0, 0, true)
        .build()

    fun build(state: ProgressSnapshot, hideTitles: Boolean): Notification {
        val count = context.resources.getQuantityString(R.plurals.library_progress_count, state.total,
            state.done, state.total)
        val percent = percent(state)
        val progress = builder()
            .setContentTitle(context.getString(R.string.library_progress_total, count, percent))
            .setContentText(context.getString(R.string.library_updating_library_message))
            .setProgress(state.total, state.done, false)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        val titles = state.titles.takeUnless { hideTitles }.orEmpty().map { it.chop(TITLE_LENGTH) }

        if (titles.isEmpty()) return progress.build()

        val public = progress.build()
        // A collapsed progress notification can replace its entire text line with the progress bar.
        val current = context.getString(R.string.library_progress_current, state.done, state.total,
            percent, titles.first())
        val expanded = NotificationCompat.BigTextStyle()
            .setBigContentTitle(context.getString(R.string.notification_library_updating_title, percent))
            .bigText((listOf(count) + titles).joinToString("\n"))

        return progress.setContentTitle(current)
            .setStyle(expanded)
            .setPublicVersion(public)
            .build()
    }

    private fun percent(state: ProgressSnapshot): String {
        val format = NumberFormat.getPercentInstance().apply {
            roundingMode = RoundingMode.DOWN
            maximumFractionDigits = 0
        }

        return format.format(state.done.toDouble() / state.total.coerceAtLeast(1))
    }

    private fun builder() = NotificationCompat.Builder(context, ShadeChannel.LIBRARY_PROGRESS.id)
        .setSmallIcon(R.drawable.ic_notification)
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setSilent(true)
        .addAction(0, context.getString(R.string.common_cancel), LibraryUpdateReceiver.cancel(context))
}
