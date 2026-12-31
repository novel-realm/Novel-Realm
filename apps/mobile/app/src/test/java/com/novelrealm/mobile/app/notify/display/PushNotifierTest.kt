package com.novelrealm.mobile.app.notify.display

import android.app.Notification
import android.content.Context
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationManagerCompat
import androidx.test.core.app.ApplicationProvider
import com.novelrealm.client.model.SocialInboxResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.app.notify.catchup.NotificationShade
import com.novelrealm.mobile.core.data.notification.FakeNotificationApi
import com.novelrealm.mobile.core.data.notification.notificationRepository
import com.novelrealm.mobile.core.designsystem.social.NrNoticeBadge
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens
import com.novelrealm.mobile.feature.inbox.feed.inboxNotice
import com.novelrealm.mobile.testing.ScreenshotApplication
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], application = ScreenshotApplication::class)
class PushNotifierTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val notifier = PushNotifier(context)
    private val manager = NotificationManagerCompat.from(context)
    private val api = FakeNotificationApi()
    private val shade = NotificationShade(notificationRepository(api), notifier::posted, notifier::dismissRead,
        renew = { notifier.renew(pushMessageOf(it, 7)) })

    @Test
    fun heartsCarryTheActorOnThePrivateAlertOnly() = runTest {
        createPushChannels(context)

        for (kind in listOf("POST_COMMENT_REACTION", "POST_LIKE")) {
            val heart = inboxNotice("social-17", kind).copy(postId = 8)

            notifier.show(pushMessageOf(heart, 7))

            val alert = manager.activeNotifications.single { it.tag == heart.id }.notification

            assertNotNull(alert.getLargeIcon())
            assertNull(alert.publicVersion.getLargeIcon())
        }

        notifier.show(pushMessageOf(inboxNotice("bell-18", "REACTION"), 7))

        assertNull(manager.activeNotifications.single { it.tag == "bell-18" }.notification.getLargeIcon())
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun aHeartKeepsItsBadgeOnTheInitialWhenTheActorHasNoPhoto() = runTest {
        val notice = inboxNotice("social-18", "POST_COMMENT_REACTION")
        val image = requireNotNull(context.heartPortrait(notice))
        val radius = (NrNoticeBadge.diameter.value * context.resources.displayMetrics.density / 2).toInt()
        val center = image.width - radius

        assertEquals(NrSharedTokens.Light.onMedia.toArgb(), image.getPixel(center, center))
        assertEquals(NrNoticeBadge.heart.second.toArgb(), image.getPixel(center, center - radius + 2))
        assertEquals(0, image.getPixel(0, 0))
    }

    @Test
    fun markingAPublicationReplacesItsVisibleWordsEvenWhileTheAlertIsUnread() = runTest {
        createPushChannels(context)

        val post = inboxNotice("social-11", "FOLLOWED_POST").copy(postId = 8, excerpt = "The ending")
        val comment = post.copy(id = "social-12", kind = "POST_COMMENT_REPLY", replyId = 23, excerpt = "A reply")
        val hidden = context.getString(R.string.ui_preview_spoiler_hidden)
        notifier.show(pushMessageOf(post, 7))
        notifier.show(pushMessageOf(comment, 7))
        assertEquals("The ending", text(post.id))
        assertEquals("A reply", text(comment.id))

        api.onInbox = { _, _, _ -> SocialInboxResponse(listOf(comment.copy(excerpt = null)), "12", 2) }
        api.onTarget = { key ->
            assertEquals(post.id, key)
            post.copy(excerpt = null)
        }

        assertTrue(shade.reconcile())
        assertEquals(hidden, text(post.id))
        assertEquals(hidden, text(comment.id))

        api.onInbox = { _, _, _ ->
            manager.cancel(post.id, 0)
            SocialInboxResponse(listOf(post, comment), null, 2)
        }

        assertTrue(shade.reconcile())
        assertEquals("A reply", text(comment.id))
        assertEquals(listOf(comment.id), notifier.posted().map { it.id })
    }

    private fun text(key: String): CharSequence? = manager.activeNotifications.single { it.tag == key }
        .notification.extras.getCharSequence(Notification.EXTRA_TEXT)
}
