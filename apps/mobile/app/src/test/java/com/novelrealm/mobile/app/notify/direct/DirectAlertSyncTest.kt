package com.novelrealm.mobile.app.notify.direct

import android.app.Notification
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.test.core.app.ApplicationProvider
import com.novelrealm.client.api.DirectConversationApi
import com.novelrealm.client.model.CursorPageResponseDirectAlertResponse
import com.novelrealm.client.model.DirectAlertResponse
import com.novelrealm.client.model.PreviewResponse
import com.novelrealm.mobile.app.notify.display.createPushChannels
import com.novelrealm.mobile.core.data.messages.ConversationRepository
import com.novelrealm.mobile.core.data.notification.PushStore
import com.novelrealm.mobile.core.data.shade.AlertPlace
import com.novelrealm.mobile.core.data.shade.PushTarget
import com.novelrealm.mobile.core.data.shade.pushTargetOf
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.data.session.TokenStore
import com.novelrealm.mobile.testing.InMemorySharedPreferences
import com.novelrealm.mobile.testing.InMemoryTokenVault
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.unusedApi
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], application = ScreenshotApplication::class)
class DirectAlertSyncTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val manager = NotificationManagerCompat.from(context)
    private val notifier = DirectMessageNotifier(context)
    private val session = SessionStore(TokenStore(InMemoryTokenVault()) { InMemorySharedPreferences() })
    private val store = PushStore(InMemorySharedPreferences())
    private var unread = listOf(alert(4, 91, "Original"))
    private var page: (Long) -> CursorPageResponseDirectAlertResponse = { pageOf(unread) }
    private val api = object : DirectConversationApi by unusedApi<DirectConversationApi>() {
        override suspend fun alerts(after: Long?) = page(requireNotNull(after))
    }

    private val sync = DirectAlertSync(session, { ConversationRepository(api) }, store, notifier)

    @Before
    fun signedIn() {
        session.onAuthenticated("a.b.c", "Member", 128)
        store.startDirect(128, 0)
        createPushChannels(context)
    }

    @Test
    fun firstSignInStartsAfterTheExistingUnreadHistory() = runTest {
        store.clear()
        assertTrue(sync.reconcile())
        assertTrue(manager.activeNotifications.isEmpty())

        unread = listOf(alert(4, 92, "New"))
        assertTrue(sync.reconcile())

        assertEquals(listOf("New"), history(4))
        assertEquals(92L, alerts().single().notification.`when`)
    }

    @Test
    fun aLatePushCanCrossTheInitialSnapshotOnlyOnceAndOnlyForItsConversation() = runTest {
        store.clear()
        unread = unread + alert(7, 92, "Old")
        assertTrue(sync.reconcile())
        assertTrue(manager.activeNotifications.isEmpty())

        store.startDirect(128, 90, 4)
        assertTrue(sync.reconcile())
        assertEquals(listOf("Original"), history(4))
        assertEquals(1, alerts().size)

        manager.cancel("dm:4", 0)
        store.startDirect(128, 90, 4)
        assertTrue(sync.reconcile())
        assertTrue(manager.activeNotifications.isEmpty())
    }

    @Test
    fun blockingDuringARefreshRejectsMessagesFromBeforeTheBlock() = runTest {
        page = {
            notifier.blocked(2)
            pageOf(unread)
        }

        assertTrue(sync.reconcile())
        assertTrue(manager.activeNotifications.isEmpty())
    }

    @Test
    fun viewingARequestSilencesOnlyMessagesActuallyDisplayed() = runTest {
        store.clear()
        assertTrue(sync.reconcile())
        notifier.enter(4)
        store.recordDirect(128, 4, 91)
        notifier.leave(4)
        store.startDirect(128, 90, 4)
        assertTrue(sync.reconcile())
        assertTrue(manager.activeNotifications.isEmpty())

        unread = listOf(alert(4, 92, "Unseen"))
        assertTrue(sync.reconcile())
        assertEquals(listOf("Unseen"), history(4))
    }

    @Test
    fun leavingAChatWithAnUnseenMessageAllowsCatchUp() = runTest {
        notifier.enter(4)
        assertTrue(sync.reconcile())
        assertTrue(manager.activeNotifications.isEmpty())

        notifier.leave(4)
        assertTrue(sync.reconcile())

        assertEquals(listOf("Original"), history(4))
    }

    @Test
    fun aRepeatedCursorCannotClearAConversationFromAMissingPage() = runTest {
        assertTrue(sync.reconcile())
        page = { pageOf(emptyList(), "1") }

        assertFalse(sync.reconcile())

        assertEquals(listOf("Original"), history(4))
    }

    @Test
    fun anOpenChatSuppressesOnlyItselfAndCatchesOtherConversationsAcrossPages() = runTest {
        notifier.enter(4)
        page = { after ->
            if (after == 0L) pageOf(unread, "4") else pageOf(listOf(alert(7, 92, "Another")))
        }

        assertTrue(sync.reconcile())

        assertEquals(listOf("dm:7"), alerts().map { it.tag })
        notifier.leave(4)
        unread = listOf(alert(4, 93, "New"))
        assertTrue(sync.reconcile())
        assertEquals(listOf("New"), history(4))
    }

    @Test
    fun anEditedPreviewAndARetractionReplaceHistoryWithoutRestoringOldWords() = runTest {
        val edited = alert(4, 91, "Edited")
        assertTrue(sync.reconcile())
        assertEquals(listOf("Original"), history(4))

        unread = listOf(edited)
        assertTrue(sync.reconcile())
        assertEquals(listOf("Edited"), history(4))

        unread = listOf(alert(4, 92, "Next"))
        assertTrue(sync.reconcile())
        assertEquals(listOf("Next"), history(4))

        unread = emptyList()
        assertTrue(sync.reconcile())
        assertTrue(manager.activeNotifications.isEmpty())
    }

    @Test
    fun aPartialReadOnAnotherDeviceKeepsOnlyTheLaterMessageAndAFullReadClearsIt() = runTest {
        val next = alert(4, 92, "Next")
        unread = listOf(next.copy(messages = unread.single().messages + next.messages))
        assertTrue(sync.reconcile())
        assertEquals(listOf("Original", "Next"), history(4))

        unread = listOf(next)
        assertTrue(sync.reconcile())
        assertEquals(listOf("Next"), history(4))

        unread = emptyList()
        assertTrue(sync.reconcile())
        assertTrue(manager.activeNotifications.isEmpty())
    }

    @Test
    fun dismissingAConversationSurvivesProcessRestartUntilAnotherMessageArrives() = runTest {
        assertTrue(sync.reconcile())
        manager.cancel("dm:4", 0)

        val restarted = DirectAlertSync(session, { ConversationRepository(api) }, store, DirectMessageNotifier(context))

        assertTrue(restarted.reconcile())

        assertTrue(manager.activeNotifications.isEmpty())

        val next = alert(4, 92, "Next")
        unread = listOf(next.copy(messages = unread.single().messages + next.messages))
        assertTrue(restarted.reconcile())
        assertEquals(listOf("Next"), history(4))
    }

    @Test
    fun aFailureOnTheNextPageKeepsTheOldSnapshotForRetry() = runTest {
        assertTrue(sync.reconcile())
        page = { after ->
            if (after != 0L) throw IOException("offline")

            pageOf(listOf(alert(1, 25, "Other")), "1")
        }

        assertFalse(sync.reconcile())

        assertEquals(listOf("Original"), history(4))
        assertEquals(1, alerts().size)
    }

    @Test
    fun changingAccountWhileFetchingCannotExposeThePreviousReadersMessages() = runTest {
        page = {
            session.onLoggedOut()
            session.onAuthenticated("c.d.e", "Other", 129)
            pageOf(unread)
        }

        assertTrue(sync.reconcile())

        assertTrue(manager.activeNotifications.isEmpty())
        assertEquals(0L, store.lastDirect(128, 4))
    }

    @Test
    fun hidingPreviewsOrBlockingTheSenderRemovesTheOldText() = runTest {
        assertTrue(sync.reconcile())
        unread = listOf(unread.single().copy(messages = listOf(PreviewResponse(91, "Original", "HIDDEN", 91))))

        assertTrue(sync.reconcile())

        val notification = alerts().single().notification
        assertFalse(notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString().contains("Original"))
        assertFalse(notification.extras.containsKey(Notification.EXTRA_MESSAGES))
        notifier.blocked(2)
        assertTrue(manager.activeNotifications.isEmpty())
    }

    @Test
    fun severalConversationsStackUnderOneEntryThatLeadsToTheMessages() = runTest {
        unread = listOf(alert(4, 91, "Original"), alert(7, 92, "Another"))
        assertTrue(sync.reconcile())

        val stack = manager.activeNotifications.single { it.tag == "summary:messages" }.notification
        val opened = pushTargetOf(shadowOf(checkNotNull(stack.contentIntent)).savedIntent)
        val chat = pushTargetOf(shadowOf(checkNotNull(alerts().first { it.tag == "dm:4" }.notification.contentIntent))
            .savedIntent)

        assertEquals(PushTarget.of(AlertPlace.Messages), opened)
        assertEquals(PushTarget(91, conversationId = 4, recipientId = 128), chat)
        assertEquals(listOf("messages"), manager.activeNotifications.map { it.notification.group }.distinct())

        unread = listOf(alert(7, 92, "Another"))
        assertTrue(sync.reconcile())
        assertEquals(setOf("dm:7", "summary:messages"), manager.activeNotifications.map { it.tag }.toSet())
    }

    /** The alerts of the conversations, without the entry they stack under. */
    private fun alerts() = manager.activeNotifications.filter { it.tag != "summary:messages" }

    private fun history(id: Long): List<String> {
        val entry = manager.activeNotifications.single { it.tag == "dm:$id" }
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(entry.notification)

        return requireNotNull(style).messages.map { it.text.toString() }
    }

    private fun alert(chat: Long, id: Long, text: String) = DirectAlertResponse(
        conversationId = chat, senderId = 2, senderName = "Reader", recipientId = 128,
        messages = listOf(PreviewResponse(id, text, "TEXT", id)),
    )

    private fun pageOf(items: List<DirectAlertResponse>, cursor: String? = null) =
        CursorPageResponseDirectAlertResponse(items, cursor)
}
