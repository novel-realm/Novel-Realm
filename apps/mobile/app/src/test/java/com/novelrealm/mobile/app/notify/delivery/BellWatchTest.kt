package com.novelrealm.mobile.app.notify.delivery

import com.novelrealm.client.model.UnreadCountResponse
import com.novelrealm.mobile.core.data.live.BellChange
import com.novelrealm.mobile.core.data.notification.FakeNotificationApi
import com.novelrealm.mobile.core.data.notification.PushStore
import com.novelrealm.mobile.core.data.notification.notificationRepository
import com.novelrealm.mobile.testing.InMemorySharedPreferences
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

private const val CATCH_UP = "catch-up"
private const val RECONCILE = "reconcile"

class BellWatchTest {

    private val store = PushStore(InMemorySharedPreferences())
    private var unread = 2L
    private val api = FakeNotificationApi().apply {
        onUnreadCount = { UnreadCountResponse(unread) }
        onMarkAllRead = { unread = 0 }
    }

    private val notifications = notificationRepository(api)
    private val asked = mutableListOf<String>()
    private val watch = BellWatch(notifications, store, { asked += CATCH_UP }, { asked += RECONCILE })

    @Test
    fun aLineThisPhoneNeverShowedOrAnUnknownChangeAsksForTheCatchUp() = runTest {
        watch.changed(BellChange(seq = 3, unreadCount = 1))
        store.startInbox(3)
        watch.changed(BellChange(seq = 4, unreadCount = 1))
        watch.changed(null)

        assertEquals(List(3) { CATCH_UP }, asked)
    }

    @Test
    fun aLineTheCatchUpHasNothingToShowForIsAskedForOnce() = runTest {
        store.startInbox(3)

        watch.changed(BellChange(seq = 5, unreadCount = 2))
        notifications.unreadCount()
        notifications.mark(null, read = true)
        watch.changed(BellChange(seq = 5, unreadCount = 0))

        assertEquals(listOf(CATCH_UP), asked)
    }

    @Test
    fun aReadOrAWithdrawalElsewhereTakesTheCountAndClearsTheShade() = runTest {
        store.startInbox(3)

        watch.changed(BellChange(seq = 3, unreadCount = 2))

        assertEquals(2L, notifications.unread.value)
        assertEquals(listOf(RECONCILE), asked)
    }

    @Test
    fun theEchoOfAReadMadeHereAsksForNothing() = runTest {
        store.startInbox(3)
        notifications.unreadCount()
        notifications.mark(null, read = true)

        watch.changed(BellChange(seq = 3, unreadCount = 0))

        assertEquals(emptyList<String>(), asked)
    }
}
