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
    fun anAlertPeopleShareIsWrittenAgainOnlyOnceTheyChanged() = runTest {
        val alerts = listOf(
            PostedAlert("bell-1", people = 2, actorId = 7),
            PostedAlert("bell-2", people = 2, actorId = 7),
            PostedAlert("bell-3", people = 3, actorId = 7),
            PostedAlert("bell-4", people = 2, actorId = 7),
            PostedAlert("bell-5", people = 1, actorId = 7),
            PostedAlert("bell-6"),
        )

        val lines = listOf(
            inboxNotice("bell-1", "REACTION").copy(actorId = 7, eventCount = 2),
            inboxNotice("bell-2", "REACTION").copy(actorId = 8, eventCount = 1),
            inboxNotice("bell-3", "REACTION").copy(actorId = 7, eventCount = 2),
            inboxNotice("bell-5", "REACTION").copy(actorId = 8, eventCount = 1),
            inboxNotice("bell-6").copy(actorId = 7),
        )

        var pages = 0
        val renewed = mutableListOf<String>()
        api.onActive = { ids -> ids - "bell-4" }
        api.onInbox = { unreadOnly, _, _ ->
            assertTrue(unreadOnly)
            pages++
            SocialInboxResponse(lines, null, lines.size.toLong())
        }

        val reconciled = NotificationShade(notificationRepository(api), { alerts }, dismissed::add,
            { renewed += it.id }).reconcile()

        assertTrue(reconciled)
        assertEquals(1, pages)
        assertEquals(listOf(setOf("bell-4")), dismissed)
        assertEquals(listOf("bell-2", "bell-3", "bell-5"), renewed)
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
