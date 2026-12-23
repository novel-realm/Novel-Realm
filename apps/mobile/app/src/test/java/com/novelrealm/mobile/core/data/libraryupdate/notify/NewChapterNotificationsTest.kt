package com.novelrealm.mobile.core.data.libraryupdate.notify

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.graphics.Bitmap
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.test.core.app.ApplicationProvider
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.libraryupdate.run.UpdatedNovel
import com.novelrealm.mobile.core.data.shade.AlertPlace
import com.novelrealm.mobile.core.data.shade.PushTarget
import com.novelrealm.mobile.core.data.shade.pushTargetOf
import com.novelrealm.mobile.core.database.networkChapter
import com.novelrealm.mobile.core.database.networkNovel
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

private const val ICON_SIZE = 192

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class NewChapterNotificationsTest {

    @Test
    fun hiddenTitlesPostOnlyTheTotalsAndNeverFetchACover() = runTest {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val notifications = NewChapterNotifications(context, NotificationManagerCompat.from(context),
            hideTitles = { true }) { error("Private updates must skip covers") }
        val first = networkNovel("First private title").copy(id = 7)
        val second = networkNovel("Second private title").copy(id = 8)

        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        notifications.show(listOf(
            UpdatedNovel(first, listOf(networkChapter(first.id, 1), networkChapter(first.id, 2))),
            UpdatedNovel(second, listOf(networkChapter(second.id, 1))),
        ), "local")

        assertOnlyTotals(context, chapters = 3, novels = 2)
    }

    @Test
    fun enablingPrivacyDuringCoverLoadingDiscardsTheDetailedNotification() = runTest {
        val context = ApplicationProvider.getApplicationContext<Application>()
        var hidden = false
        val first = networkNovel().copy(id = 7)
        val second = networkNovel().copy(id = 8)
        val notifications = NewChapterNotifications(context, NotificationManagerCompat.from(context),
            hideTitles = { hidden }) {
            if (it.id == second.id) hidden = true
            Bitmap.createBitmap(ICON_SIZE, ICON_SIZE, Bitmap.Config.ARGB_8888)
        }

        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        notifications.show(listOf(
            UpdatedNovel(first, listOf(networkChapter(first.id, 1).copy(id = 70))),
            UpdatedNovel(second, listOf(networkChapter(second.id, 1).copy(id = 80))),
        ), "local")

        assertOnlyTotals(context, chapters = 2, novels = 2)
    }

    private fun assertOnlyTotals(context: Application, chapters: Int, novels: Int) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notice = shadowOf(manager).allNotifications.single()
        val title = context.resources.getQuantityString(R.plurals.notification_library_chapters_generic_message,
            chapters, chapters)
        val summary = context.resources.getQuantityString(R.plurals.notification_library_new_chapters_summary,
            novels, novels)

        assertEquals(title, notice.extras.getCharSequence(NotificationCompat.EXTRA_TITLE).toString())
        assertEquals(summary, notice.extras.getCharSequence(NotificationCompat.EXTRA_TEXT).toString())
        assertNull(notice.extras.getCharSequence(NotificationCompat.EXTRA_BIG_TEXT))
        assertNull(notice.getLargeIcon())
        assertEquals(0, notice.actions.orEmpty().size)
        assertEquals(PushTarget.of(AlertPlace.NewChapters), targetOf(notice))
    }

    @Test
    fun eachNovelRingsWithItsCoverAtAHighPriority() = runTest {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val icon = Bitmap.createBitmap(ICON_SIZE, ICON_SIZE, Bitmap.Config.ARGB_8888)
        val notifications = NewChapterNotifications(context, NotificationManagerCompat.from(context)) { icon }
        val novel = networkNovel().copy(id = 7)

        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        notifications.show(listOf(UpdatedNovel(novel, listOf(networkChapter(novel.id, 1).copy(id = 70)))), "local")

        val posted = shadowOf(context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .allNotifications
        val ofTheNovel = posted.single { it.extras.getCharSequence(NotificationCompat.EXTRA_TITLE) == novel.title }

        // Mihon rings with the priority of the notification, which a channel replaces from Android 8 on.
        @Suppress("DEPRECATION")
        val priorities = posted.map { it.priority }

        assertEquals(2, posted.size)
        assertEquals(PushTarget.book("local", 7, 70), targetOf(ofTheNovel))
        assertEquals(PushTarget.of(AlertPlace.NewChapters), targetOf(posted.single { it != ofTheNovel }))
        assertNotNull(ofTheNovel.getLargeIcon())
        assertEquals(listOf(NotificationCompat.PRIORITY_HIGH, NotificationCompat.PRIORITY_HIGH), priorities)
    }

    @Test
    fun theLastNovelDismissedTakesTheSummaryWithIt() = runTest {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val notifications = NewChapterNotifications(context, NotificationManagerCompat.from(context)) { null }
        val shade = shadowOf(context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
        val novels = listOf(7L, 8L).map { networkNovel("Novel $it").copy(id = it) }

        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        notifications.show(novels.map { UpdatedNovel(it, listOf(networkChapter(it.id, 1))) }, "local")

        notifications.dismiss("local", 7)
        assertEquals(2, shade.allNotifications.size)

        notifications.dismiss("local", 8)
        assertEquals(emptyList<Notification>(), shade.allNotifications)
    }

    private fun targetOf(notice: Notification) =
        pushTargetOf(shadowOf(checkNotNull(notice.contentIntent)).savedIntent)
}
