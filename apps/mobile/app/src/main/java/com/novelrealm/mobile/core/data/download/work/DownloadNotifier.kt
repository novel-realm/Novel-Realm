// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/data/download/DownloadNotifier.kt.
// Modified for Novel Realm: a chapter is one request, so the progress is the queue's rather than a chapter's pages;
// the warnings and errors are values worded here, the site's failure in the reader's words; Show novel opens the
// novel's page in the profile open; no hidden content setting.
package com.novelrealm.mobile.core.data.download.work

import android.app.Notification
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.ForegroundInfo
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.download.queue.Download
import com.novelrealm.mobile.core.data.download.queue.DownloadError
import com.novelrealm.mobile.core.data.download.queue.DownloadNotifierBridge
import com.novelrealm.mobile.core.data.download.queue.DownloadProblem
import com.novelrealm.mobile.core.data.download.queue.DownloadWarning
import com.novelrealm.mobile.core.data.shade.AlertPlace
import com.novelrealm.mobile.core.data.shade.PushTarget
import com.novelrealm.mobile.core.data.shade.chop
import com.novelrealm.mobile.core.data.shade.openAppIntent
import com.novelrealm.mobile.core.data.shade.post
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.sitenetwork.sites.SiteFailure
import com.novelrealm.mobile.core.ui.novel.chapterDisplayTitle
import com.novelrealm.mobile.core.ui.siteerror.message
import kotlinx.coroutines.flow.StateFlow

private const val PROGRESS_CHANNEL = "downloader_progress"
private const val ERROR_CHANNEL = "downloader_error"
internal val downloadChannels = setOf(PROGRESS_CHANNEL, ERROR_CHANNEL)
private const val PROGRESS_ID = -201
private const val PAUSED_ID = -202
private const val ERROR_ID = -203
private const val TITLE_LENGTH = 15
private const val LINE_LENGTH = 30
private const val PROGRESS_INTERVAL_MS = 500L
private const val WARNING_TIMEOUT_MS = 30_000L

/**
 * The notifications of the downloader: the chapter downloading with Pause, the queue paused, and what went wrong, each
 * about a novel with Show novel. A tap opens the download queue. [profile] names the profile open, whose ids the
 * novels carry.
 */
class DownloadNotifier(
    context: Context,
    private val queue: StateFlow<List<Download>>,
    private val profile: () -> String? = { null },
) : DownloadNotifierBridge {

    private val appContext = context.applicationContext
    private val manager = NotificationManagerCompat.from(appContext)

    @Volatile
    private var lastProgress = 0L

    init {
        createDownloadChannels(appContext)
    }

    /** The notification the worker runs in the foreground with, so Android keeps the downloads going. */
    fun foregroundInfo(): ForegroundInfo {
        val notification = progress(null)

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(PROGRESS_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(PROGRESS_ID, notification)
        }
    }

    @Synchronized
    override fun onProgressChange(download: Download) {
        val now = SystemClock.elapsedRealtime()
        val complete = download.status == Download.State.DOWNLOADED

        if (!complete && now - lastProgress < PROGRESS_INTERVAL_MS) return

        lastProgress = now
        manager.cancel(PAUSED_ID)
        manager.post(appContext, PROGRESS_ID, progress(download))
    }

    override fun onPaused() {
        manager.post(appContext, PAUSED_ID, builder(PROGRESS_CHANNEL)
            .setContentTitle(appContext.getString(R.string.notification_download_paused_title))
            .setContentText(appContext.getString(R.string.notification_download_paused_message))
            .setSmallIcon(android.R.drawable.ic_media_pause)
            .addAction(0, appContext.getString(R.string.notification_download_resume_label),
                DownloadActionReceiver.pending(appContext, DownloadActionReceiver.ACTION_RESUME))
            .addAction(0, appContext.getString(R.string.notification_download_cancel_all_label),
                DownloadActionReceiver.pending(appContext, DownloadActionReceiver.ACTION_CLEAR))
            .build())
    }

    override fun onComplete() = dismissProgress()

    override fun onWarning(warning: DownloadWarning) {
        val text = appContext.getString(warning.message)

        manager.post(appContext, ERROR_ID, builder(ERROR_CHANNEL)
            .setContentTitle(appContext.getString(R.string.notification_download_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setAutoCancel(true)
            .setTimeoutAfter(WARNING_TIMEOUT_MS)
            .build())
    }

    /** As Mihon's, the failure stays until it is swiped away, where a warning goes with its tap. */
    override fun onError(error: DownloadError) {
        val download = error.download
        val text = appContext.getString(error.message)
        val title = download?.let { "${it.novel.title}: ${it.chapterTitle(appContext)}" }
            ?: appContext.getString(R.string.notification_download_title)

        manager.post(appContext, ERROR_ID, builder(ERROR_CHANNEL)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .showNovel(appContext, profile(), download?.novel?.id)
            .build())
    }

    override fun dismissProgress() {
        manager.cancel(PROGRESS_ID)
        manager.cancel(PAUSED_ID)
    }

    private fun progress(download: Download?): Notification {
        // A chapter just finished tells its progress before it leaves the queue
        val remaining = queue.value.count { it.status != Download.State.DOWNLOADED }

        return builder(PROGRESS_CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(download?.title(appContext) ?: appContext.getString(R.string.notification_download_title))
            .setContentText(appContext.resources.getQuantityString(
                R.plurals.notification_download_progress_message, remaining, remaining,
            ))
            .setProgress(0, 0, true)
            .setOngoing(true)
            .addAction(0, appContext.getString(R.string.notification_download_pause_label),
                DownloadActionReceiver.pending(appContext, DownloadActionReceiver.ACTION_PAUSE))
            .showNovel(appContext, profile(), download?.novel?.id)
            .build()
    }

    private fun builder(channel: String) = NotificationCompat.Builder(appContext, channel)
        .setOnlyAlertOnce(true)
        .setSilent(true)
        .setContentIntent(openAppIntent(appContext, AlertPlace.DownloadQueue))
}

/** The channels of the downloads, named again when the language changes. */
fun createDownloadChannels(context: Context) {
    NotificationManagerCompat.from(context).createNotificationChannelsCompat(listOf(
        NotificationChannelCompat.Builder(PROGRESS_CHANNEL, NotificationManagerCompat.IMPORTANCE_LOW)
            .setName(context.getString(R.string.notification_downloads_channel_title)).build(),
        NotificationChannelCompat.Builder(ERROR_CHANNEL, NotificationManagerCompat.IMPORTANCE_LOW)
            .setName(context.getString(R.string.notification_download_errors_channel_title)).build(),
    ))
}

/** Mihon's Show manga: the page of [novelId] in [profile], the profile open, when there is one. */
private fun NotificationCompat.Builder.showNovel(context: Context, profile: String?, novelId: Long?):
    NotificationCompat.Builder {
    if (profile == null || novelId == null) return this

    return addAction(0, context.getString(R.string.notification_download_show_novel_label),
        openAppIntent(context, PushTarget.book(profile, novelId), "download:$profile:$novelId"))
}

/** Mihon's "Title - chapter", each part cut short so that the line fits. */
private fun Download.title(context: Context): String =
    "${novel.title.chop(TITLE_LENGTH)} - ${chapterTitle(context)}".chop(LINE_LENGTH)

private fun Download.chapterTitle(context: Context): String =
    chapterDisplayTitle(chapter.name, chapter.chapterNumber).resolve(context)

@get:StringRes
private val DownloadWarning.message: Int get() = when (this) {
    DownloadWarning.NO_NETWORK -> R.string.notification_download_no_network_message
    DownloadWarning.NO_WIFI -> R.string.notification_download_no_wifi_message
    DownloadWarning.LARGE_QUEUE -> R.string.notification_download_large_queue_message
}

/** What the reader says of the site's failure, else Mihon's own words for the downloader's failures. */
@get:StringRes
private val DownloadError.message: Int get() = when (problem) {
    DownloadProblem.NO_FOLDER -> R.string.notification_download_no_folder_message
    DownloadProblem.NO_SPACE -> R.string.notification_download_no_space_message
    DownloadProblem.SITE, DownloadProblem.UNKNOWN -> siteMessage(download?.failure)
}

@StringRes
private fun siteMessage(failure: String?): Int = SiteFailure.entries.firstOrNull { it.code == failure }?.message
    ?: R.string.notification_download_unknown_error_message
