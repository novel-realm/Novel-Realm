package com.novelrealm.mobile.app.notify.catchup

import com.novelrealm.client.model.NotificationResponse
import com.novelrealm.client.model.NotificationType
import com.novelrealm.client.model.PageResponseNotificationResponse
import com.novelrealm.mobile.app.notify.delivery.PushHandler
import com.novelrealm.mobile.app.notify.display.PushMessage
import com.novelrealm.mobile.core.data.comments.post.PostCommentSource
import com.novelrealm.mobile.core.data.notification.CATCH_UP_PAGE_SIZE
import com.novelrealm.mobile.core.data.notification.FakeNotificationApi
import com.novelrealm.mobile.core.data.notification.NotificationQuery
import com.novelrealm.mobile.core.data.notification.PushStore
import com.novelrealm.mobile.core.data.notification.notification
import com.novelrealm.mobile.core.data.notification.notificationPage
import com.novelrealm.mobile.core.data.notification.notificationRepository
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.data.session.TokenStore
import com.novelrealm.mobile.core.database.write.KeyedLocks
import com.novelrealm.mobile.testing.InMemorySharedPreferences
import com.novelrealm.mobile.testing.InMemoryTokenVault
import com.novelrealm.mobile.testing.unusedApi
import java.io.IOException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val TOKEN = "header.payload.signature"
private const val ON_SCREEN = 25L

class NotificationCatchUpTest {

    private val api = FakeNotificationApi()
    private val store = PushStore(InMemorySharedPreferences())
    private val session = SessionStore(TokenStore(InMemoryTokenVault()) { InMemorySharedPreferences() })
    private val shown = mutableListOf<PushMessage>()
    private val catchUp = NotificationCatchUp(notificationRepository(api), store, session) { shown += it }

    // What the server holds, by seq: an ask after a seq gets the unread ones above it, the oldest first.
    private var server: List<NotificationResponse> = emptyList()
    private val asked = mutableListOf<NotificationQuery>()

    @Before
    fun setUp() {
        session.onAuthenticated(TOKEN, "Lectrice")
        api.onQuery = { query -> answer(query) }
        api.onInbox = { _, _, _ ->
            val rows = answer(NotificationQuery(false, 0, 0, 1)).content.map { with(api) { it.notice() } }

            com.novelrealm.client.model.SocialInboxResponse(rows, null, 0)
        }
    }

    @Test
    fun aFirstRunStartsFromTheNewestAndShowsNothing() = runTest {
        server = listOf(notification(id = 9))

        assertTrue(catchUp.run())

        assertEquals(9L, store.highestSeq.value)
        assertEquals(emptyList<PushMessage>(), shown)
    }

    @Test
    fun aFirstRunOnAnEmptyInboxStartsFromZero() = runTest {
        assertTrue(catchUp.run())

        assertEquals(0L, store.highestSeq.value)
    }

    @Test
    fun firstHintsInEitherOrderDeliverBothMentionsExactlyOnce() = runTest {
        session.onAuthenticated(TOKEN, "Reader", userId = 7)
        server = listOf(101L, 102L).map { notification(it).copy(type = NotificationType.MENTION) }

        val handler = PushHandler(session, store, {}) {}

        for (order in listOf(listOf(102, 101), listOf(101, 102))) {
            store.clear()
            shown.clear()

            for (seq in order) {
                handler.onMessage(mapOf("recipientId" to "7", "notificationId" to "$seq", "seq" to "$seq"))
                catchUp.run()
            }

            assertEquals(listOf(101L, 102L), shown.map { it.seq })
            assertEquals(102L, store.highestSeq.value)
        }
    }

    @Test
    fun aPreparedRegistrationLeavesEarlierHistoryInTheInbox() = runTest {
        server = listOf(notification(id = 100))
        catchUp.prepare()
        server = server + listOf(notification(id = 101), notification(id = 102))

        catchUp.prepare()
        catchUp.run()

        assertEquals(listOf(101L, 102L), shown.map { it.seq })
    }

    @Test
    fun theUnreadAfterTheKeptSeqShowTheOldestFirst() = runTest {
        store.recordSeq(5)
        server = listOf(notification(id = 4), notification(id = 6), notification(id = 8))

        assertTrue(catchUp.run())

        assertEquals(listOf(6L, 8L), shown.map { it.seq })
        assertEquals(8L, store.highestSeq.value)
    }

    @Test
    fun anOldAlertFromAFormerMemberAdvancesTheCursorWithoutRingingAgain() = runTest {
        store.recordSeq(5)
        server = listOf(notification(id = 6), notification(id = 8).copy(actorDeleted = true))

        assertTrue(catchUp.run())
        assertEquals(listOf(6L), shown.map { it.seq })
        assertEquals(8L, store.highestSeq.value)
    }

    @Test
    fun aReactionInTheConversationOnScreenIsReadThereAndRingsNowhere() = runTest {
        val read = mutableListOf<Pair<String, Long>>()
        val reactions = listOf(6L to ON_SCREEN, 7L to ON_SCREEN + 1).map { (seq, conversation) ->
            with(api) { notification(id = seq).notice() }.copy(kind = "DM_REACTION", conversationId = conversation)
        }

        store.recordSeq(5)
        api.onAlerts = { _, _ -> reactions }
        api.onReadTarget = { kind, id -> read += kind to id }

        NotificationCatchUp(notificationRepository(api), store, session, { ON_SCREEN }) { shown += it }.run()

        assertEquals(listOf("CONVERSATION" to ON_SCREEN), read)
        assertEquals(listOf(7L), shown.map { it.seq })
        assertEquals(7L, store.highestSeq.value)
    }

    @Test
    fun anOpenPostOnlyAcknowledgesArrivalsTheReaderActuallySees() = runTest {
        val notifications = notificationRepository(api)
        val incoming = NotificationCatchUp(notifications, store, session) { shown += it }
        val post = PostCommentSource(unusedApi(), 7, notifications, KeyedLocks()) { false }
        val read = mutableListOf<Pair<String, Long>>()
        api.onReadTarget = { kind, id -> read += kind to id }
        api.onAlerts = { _, _ ->
            listOf(41L, 42L, 43L).map { id ->
                with(api) { notification(id).notice() }.copy(kind = "POST_REPLY", replyId = id,
                    postId = if (id == 43L) 8 else 7)
            }
        }

        store.startInbox(0)
        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { post.changes.collect {} }

        assertTrue(incoming.run())
        assertTrue(read.isEmpty())
        post.markSeen(40)
        post.markSeen(41)
        post.markSeen(41)
        post.markSeen(43)

        assertEquals(listOf("POST_COMMENT" to 41L), read)
    }

    @Test
    fun signingOutWhileAnOpenPostReceivesAReplyCannotRestoreItsAlertOrCursor() = runTest {
        session.onAuthenticated(TOKEN, "Reader", userId = 7)

        val notifications = notificationRepository(api)
        val incoming = NotificationCatchUp(notifications, store, session) { shown += it }
        val post = PostCommentSource(unusedApi(), 7, notifications, KeyedLocks()) { false }
        api.onAlerts = { _, _ ->
            listOf(with(api) { notification(41).notice() }.copy(kind = "POST_REPLY", replyId = 41, postId = 7))
        }

        store.startInbox(0)
        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { post.changes.collect {} }

        val delivery = launch(start = CoroutineStart.UNDISPATCHED) { incoming.run() }
        assertTrue(delivery.isActive)
        session.onLoggedOut()
        store.clear()
        delivery.join()

        assertTrue(shown.isEmpty())
        assertNull(store.highestSeq.value)
    }

    @Test
    fun aFullPageAsksTheNextFromItsLastSeq() = runTest {
        assertTrue(catchUp.run())
        server = (1L..CATCH_UP_PAGE_SIZE + 3L).map { notification(id = it) }

        assertTrue(catchUp.run())

        val seed = NotificationQuery(unreadOnly = false, after = 0, page = 0, size = 1)
        val first = NotificationQuery(unreadOnly = true, after = 0, page = 0, size = CATCH_UP_PAGE_SIZE)

        assertEquals(listOf(seed, seed, first, first.copy(after = CATCH_UP_PAGE_SIZE.toLong()), seed), asked)
        assertEquals(server.map { it.seq }, shown.map { it.seq })
    }

    @Test
    fun aRunCutShortKeepsTheSeqOfWhatItShowed() = runTest {
        store.recordSeq(0)
        server = (1L..CATCH_UP_PAGE_SIZE + 3L).map { notification(id = it) }
        api.onQuery = { query -> if (query.after != 0L) throw IOException("offline") else answer(query) }

        assertFalse(catchUp.run())

        assertEquals(CATCH_UP_PAGE_SIZE.toLong(), store.highestSeq.value)
    }

    @Test
    fun delayedHintsNeverReplayAnAlreadyDeliveredPage() = runTest {
        store.recordSeq(8)
        server = listOf(notification(id = 6), notification(id = 8))

        catchUp.run(after = 5)

        assertTrue(shown.isEmpty())
    }

    @Test
    fun aSignedOutPhoneAsksNothing() = runTest {
        session.onLoggedOut()

        assertTrue(catchUp.run())

        assertEquals(emptyList<NotificationQuery>(), asked)
    }

    private fun answer(query: NotificationQuery): PageResponseNotificationResponse {
        asked += query

        val after = query.after
        val matching = server.filter { !query.unreadOnly || !it.read }
        val startingUnread = after == 0L && query.unreadOnly
        val rows = if (after != null && (after > 0 || startingUnread)) {
            matching.filter { it.seq > after }.sortedBy { it.seq }
        } else {
            matching.sortedByDescending { it.seq }
        }

        return notificationPage(rows.drop(query.page * query.size).take(query.size))
    }
}
