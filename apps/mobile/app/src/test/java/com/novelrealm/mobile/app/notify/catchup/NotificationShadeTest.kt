package com.novelrealm.mobile.app.notify.catchup

import com.novelrealm.mobile.core.data.notification.FakeNotificationApi
import com.novelrealm.mobile.core.data.notification.notificationRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class NotificationShadeTest {

    private val api = FakeNotificationApi()
    private val posted = mutableListOf("social-4", "bell-5", "bell-6")
    private val dismissed = mutableListOf<Set<String>>()
    private val shade = NotificationShade(notificationRepository(api), { posted.toList() }, dismissed::add)

    @Test
    fun aReadAndADeletedNotificationLeaveTheShadeWhileANewArrivalStays() = runTest {
        api.onActive = { ids ->
            assertEquals(listOf("social-4", "bell-5", "bell-6"), ids)
            posted.add("social-7")
            listOf("bell-5")
        }

        assertTrue(shade.reconcile())
        assertEquals(listOf(setOf("social-4", "bell-6")), dismissed)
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
