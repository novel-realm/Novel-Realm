// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/data/library/LibraryUpdateNotifier.kt.
// Modified for Novel Realm: the covers drawn as software bitmaps; each notification of a novel is tagged with the
// profile it was posted for, and opens a local target of that profile; the channels are created here.
package com.novelrealm.mobile.core.data.libraryupdate.notify

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.FileProvider
import androidx.work.ForegroundInfo
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.libraryupdate.progress.PROGRESS_CHANNEL
import com.novelrealm.mobile.core.data.libraryupdate.progress.ProgressNotification
import com.novelrealm.mobile.core.data.libraryupdate.progress.ProgressPublisher
import com.novelrealm.mobile.core.data.libraryupdate.progress.ProgressSnapshot
import com.novelrealm.mobile.core.data.libraryupdate.run.UpdateFailure
import com.novelrealm.mobile.core.data.libraryupdate.run.UpdateReport
import com.novelrealm.mobile.core.data.shade.post
import kotlinx.coroutines.CoroutineScope

private const val ERROR_CHANNEL = "library_update_errors"
internal val libraryUpdateChannels = setOf(PROGRESS_CHANNEL, ERROR_CHANNEL, CHAPTERS_CHANNEL)
private const val PROGRESS_ID = -101
private const val ERROR_ID = -102
private const val SIZE_WARNING_ID = -103
private const val WARNING_TIMEOUT_MS = 30_000L
private const val FILES_AUTHORITY_SUFFIX = ".updates"

/** Mihon's warning: more novels than this of one source in one update weigh on the site. */
internal const val NOVELS_PER_SOURCE_WARNING = 60

/**
 * The notifications of the library update, as Mihon's: its progress, with Cancel; the warning of a large update; the
 * failures, which open a file of them by error and by source; and the new chapters, a summary then one notification
 * per novel, which opens its first new chapter, with Mark as read, View chapters and Download.
 */
class LibraryUpdateNotifier(
    private val context: Context,
    scope: CoroutineScope,
    private val hideTitles: () -> Boolean,
) {

    private val manager = NotificationManagerCompat.from(context)
    private val chapters = NewChapterNotifications(context, manager, hideTitles = hideTitles)
    private val notification = ProgressNotification(context)
    private val publisher = ProgressPublisher(scope, SystemClock::elapsedRealtime) {
        manager.post(context, PROGRESS_ID, notification.build(it, hideTitles()))
    }

    /** Android keeps the name a channel was created with: a change of language creates them again. */
    fun createChannels() {
        manager.createNotificationChannelsCompat(listOf(
            NotificationChannelCompat.Builder(PROGRESS_CHANNEL, NotificationManagerCompat.IMPORTANCE_LOW)
                .setName(context.getString(R.string.notification_library_progress_channel_title)).build(),
            NotificationChannelCompat.Builder(ERROR_CHANNEL, NotificationManagerCompat.IMPORTANCE_LOW)
                .setName(context.getString(R.string.notification_library_errors_channel_title)).build(),
            NotificationChannelCompat.Builder(CHAPTERS_CHANNEL, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName(context.getString(R.string.notification_channel_chapters_title)).build(),
        ))
    }

    fun foregroundInfo(): ForegroundInfo {
        val preparing = notification.preparing()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(PROGRESS_ID, preparing, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(PROGRESS_ID, preparing)
        }
    }

    fun showProgress(updating: List<String>, done: Int, total: Int) {
        publisher.offer(ProgressSnapshot(updating, done, total))
    }

    fun cancelProgress() {
        publisher.clear()
        manager.cancel(PROGRESS_ID)
    }

    fun privacyChanged() {
        if (hideTitles()) chapters.hideDetails()
        publisher.publish()
    }

    /** Warns when one source has more novels in the update than it should be asked for at once. */
    fun showSizeWarning(sourceSizes: Collection<Int>) {
        if ((sourceSizes.maxOrNull() ?: 0) <= NOVELS_PER_SOURCE_WARNING) return

        val text = context.getString(R.string.notification_library_size_warning_message)

        manager.post(context, SIZE_WARNING_ID, NotificationCompat.Builder(context, PROGRESS_CHANNEL)
            .setContentTitle(context.getString(R.string.notification_library_warning_title))
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setTimeoutAfter(WARNING_TIMEOUT_MS)
            .build())
    }

    /** The novels the update could not check, in a file the notification opens; it stays until swiped away. */
    fun showErrors(failures: List<UpdateFailure>) {
        if (failures.isEmpty()) return

        val failed = failures.size
        val uri = FileProvider.getUriForFile(context, context.packageName + FILES_AUTHORITY_SUFFIX,
            writeErrorFile(context, failures))
        val open = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "text/plain")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)

        manager.post(context, ERROR_ID, NotificationCompat.Builder(context, ERROR_CHANNEL)
            .setContentTitle(context.resources.getQuantityString(R.plurals.notification_library_update_error_title,
                failed, failed))
            .setContentText(context.getString(R.string.notification_library_show_errors_message))
            .setSmallIcon(R.drawable.ic_notification)
            .setContentIntent(PendingIntent.getActivity(context, ERROR_ID, open, PendingIntent.FLAG_IMMUTABLE))
            .build())
    }

    /** What a run found, for [profile]: the new chapters, then the failures. */
    suspend fun announce(report: UpdateReport, profile: String) {
        chapters.show(report.updated, profile)
        showErrors(report.failures)
    }

    /** The notification of [novelId] once its chapters are marked read or downloaded, as Mihon's buttons do. */
    fun dismiss(profile: String, novelId: Long) = chapters.dismiss(profile, novelId)

    /** Every notification of the update, as a profile closes: none of them may act on the next one. */
    fun cancelAll() {
        cancelProgress()
        dismissChapters()
    }

    private fun dismissChapters() {
        manager.activeNotifications.filter { it.id == NEW_CHAPTERS_ID }.forEach { manager.cancel(it.tag, it.id) }
    }
}
