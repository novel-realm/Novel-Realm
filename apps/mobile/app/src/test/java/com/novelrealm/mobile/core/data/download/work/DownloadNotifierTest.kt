package com.novelrealm.mobile.core.data.download.work

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.download.TextSource
import com.novelrealm.mobile.core.data.download.queue.Download
import com.novelrealm.mobile.core.data.download.queue.DownloadError
import com.novelrealm.mobile.core.data.download.queue.DownloadProblem
import com.novelrealm.mobile.core.data.shade.AlertPlace
import com.novelrealm.mobile.core.data.shade.PushTarget
import com.novelrealm.mobile.core.data.shade.pushTargetOf
import com.novelrealm.mobile.core.database.networkChapter
import com.novelrealm.mobile.core.database.networkNovel
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class DownloadNotifierTest {

    @Test
    fun aFailedDownloadOffersToShowItsNovelOnlyWhileAProfileIsOpen() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val novel = networkNovel().copy(id = 7)
        val download = Download(TextSource(), novel, networkChapter(novel.id, 1).copy(id = 70))
        val error = DownloadError(DownloadProblem.UNKNOWN, download)
        var profile: String? = null
        val notifier = DownloadNotifier(context, MutableStateFlow(listOf(download))) { profile }
        val manager = shadowOf(context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
        val show = context.getString(R.string.notification_download_show_novel_label)

        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        notifier.onError(error)

        val closed = manager.allNotifications.single().actions.orEmpty().map { it.title.toString() }

        profile = "local"
        notifier.onError(error)

        val open = manager.allNotifications.single().actions.orEmpty().map { it.title.toString() }

        assertEquals(emptyList<String>(), closed)
        assertEquals(listOf(show), open)
    }

    @Test
    fun aFailedDownloadLeadsToTheQueueAndStaysUntilItIsSwipedAway() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val novel = networkNovel().copy(id = 7)
        val download = Download(TextSource(), novel, networkChapter(novel.id, 1).copy(id = 70))
        val notifier = DownloadNotifier(context, MutableStateFlow(listOf(download))) { "local" }
        val manager = shadowOf(context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)

        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        notifier.onError(DownloadError(DownloadProblem.UNKNOWN, download))

        val notice = manager.allNotifications.single()
        val opened = pushTargetOf(shadowOf(checkNotNull(notice.contentIntent)).savedIntent)

        assertEquals(0, notice.flags and Notification.FLAG_AUTO_CANCEL)
        assertEquals(PushTarget.of(AlertPlace.DownloadQueue), opened)
    }

    @Test
    fun aChapterWithoutATitleIsNamedByItsNumber() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val novel = networkNovel().copy(id = 7)
        val chapter = networkChapter(novel.id, 21).copy(id = 70, name = "")
        val download = Download(TextSource(), novel, chapter).apply { status = Download.State.DOWNLOADED }
        val notifier = DownloadNotifier(context, MutableStateFlow(listOf(download))) { "local" }
        val manager = shadowOf(context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
        val number = context.getString(R.string.common_chapter_number, "21")

        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        notifier.onProgressChange(download)

        val progress = manager.allNotifications.single().extras.getCharSequence(Notification.EXTRA_TITLE).toString()

        notifier.dismissProgress()
        notifier.onError(DownloadError(DownloadProblem.UNKNOWN, download))

        val failure = manager.allNotifications.single().extras.getCharSequence(Notification.EXTRA_TITLE).toString()

        assertEquals(listOf("${novel.title} - $number", "${novel.title}: $number"), listOf(progress, failure))
    }

    @Test
    fun theProgressCountsTheChaptersInErrorAsTheQueueDoesButNotTheOneJustFinished() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val novel = networkNovel().copy(id = 7)
        val states = listOf(Download.State.ERROR, Download.State.DOWNLOADED, Download.State.QUEUE)
        val queue = states.mapIndexed { index, state ->
            Download(TextSource(), novel, networkChapter(novel.id, index + 1).copy(id = index + 1L))
                .apply { status = state }
        }

        val notifier = DownloadNotifier(context, MutableStateFlow(queue)) { "local" }
        val manager = shadowOf(context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)

        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        notifier.onProgressChange(queue[1])

        val text = manager.allNotifications.single().extras.getCharSequence(Notification.EXTRA_TEXT).toString()

        assertEquals(context.resources.getQuantityString(R.plurals.notification_download_progress_message, 2, 2), text)
    }
}
