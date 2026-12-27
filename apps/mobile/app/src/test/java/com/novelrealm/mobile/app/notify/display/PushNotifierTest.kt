package com.novelrealm.mobile.app.notify.display

import android.app.Notification
import android.content.Context
import androidx.core.app.NotificationManagerCompat
import androidx.test.core.app.ApplicationProvider
import com.novelrealm.client.model.SocialInboxResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.app.notify.catchup.NotificationShade
import com.novelrealm.mobile.core.data.notification.FakeNotificationApi
import com.novelrealm.mobile.core.data.notification.notificationRepository
import com.novelrealm.mobile.feature.inbox.feed.inboxNotice
import com.novelrealm.mobile.testing.ScreenshotApplication
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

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
    fun markingAPublicationReplacesItsVisibleWordsEvenWhileTheAlertIsUnread() = runTest {
        createPushChannels(context)

        val post = inboxNotice("social-11", "FOLLOWED_POST").copy(postId = 8, excerpt = "The ending")
        val comment = post.copy(id = "social-12", kind = "POST_COMMENT_REACTION", replyId = 23, excerpt = "A reply")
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
