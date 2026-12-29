package com.novelrealm.mobile.app.notify.catchup

import com.novelrealm.client.model.SocialInboxResponse
import com.novelrealm.mobile.app.notify.display.PostedAlert
import com.novelrealm.mobile.core.data.notification.FakeNotificationApi
import com.novelrealm.mobile.core.data.notification.notificationRepository
import com.novelrealm.mobile.feature.inbox.feed.inboxNotice
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class NotificationShadeTest {

    private val api = FakeNotificationApi()
    private val posted = listOf("social-4", "bell-5", "bell-6").mapTo(mutableListOf()) { PostedAlert(it) }
    private val dismissed = mutableListOf<Set<String>>()
    private val shade = NotificationShade(notificationRepository(api), { posted.toList() }, dismissed::add)

    @Test
    fun aReadAndADeletedNotificationLeaveTheShadeWhileANewArrivalStays() = runTest {
        api.onActive = { ids ->
            assertEquals(listOf("social-4", "bell-5", "bell-6"), ids)
            posted.add(PostedAlert("social-7"))
            listOf("bell-5")
        }

        assertTrue(shade.reconcile())
        assertEquals(listOf(setOf("social-4", "bell-6")), dismissed)
    }

    @Test
    fun theUnreadAlertsThatMayHaveChangedAreReadAgainFromOnePageOrAloneWhenTheyLeftIt() = runTest {
        val alerts = listOf("bell-1", "bell-2", "social-3").map { PostedAlert(it, mayChange = true) } +
            PostedAlert("bell-4")

        val lines = listOf(inboxNotice("bell-1", "REACTION"), inboxNotice("bell-4"))

        var pages = 0
        val renewed = mutableListOf<String>()
        api.onActive = { ids -> ids - "bell-2" }
        api.onInbox = { unreadOnly, _, _ ->
            assertTrue(unreadOnly)
            pages++
            SocialInboxResponse(lines, null, lines.size.toLong())
        }

        api.onTarget = { inboxNotice(it, "POST_LIKE") }

        val reconciled = NotificationShade(notificationRepository(api), { alerts }, dismissed::add,
            { renewed += it.id }).reconcile()

        assertTrue(reconciled)
        assertEquals(1, pages)
        assertEquals(listOf(setOf("bell-2")), dismissed)
        assertEquals(listOf("bell-1", "social-3"), renewed)
    }

    @Test
    fun checkingOnlyDirectAlertsCanAskTheWorkerToRetry() = runTest {
        val onlyDirect = NotificationShade(notificationRepository(api), { emptyList() }, dismissed::add) { false }

        assertFalse(onlyDirect.reconcile())
        assertEquals(listOf(emptySet<String>()), dismissed)
    }

    @Test
    fun anUnreachableServerKeepsThePostedNotificationsForRetry() = runTest {
        api.onActive = { throw IOException("offline") }

        var directChecked = false
        val combined = NotificationShade(notificationRepository(api), { posted }, dismissed::add) {
            directChecked = true
            true
        }

        assertFalse(combined.reconcile())
        assertTrue(directChecked)
        assertTrue(dismissed.isEmpty())
    }
}
