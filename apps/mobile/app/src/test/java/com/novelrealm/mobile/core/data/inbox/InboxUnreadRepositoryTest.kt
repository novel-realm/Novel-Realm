package com.novelrealm.mobile.core.data.inbox

import com.novelrealm.client.api.SocialInboxApi
import com.novelrealm.client.model.NotificationReadResponse
import com.novelrealm.client.model.SocialInboxResponse
import com.novelrealm.client.model.SourceKind
import com.novelrealm.mobile.core.data.notification.FakeNotificationApi
import com.novelrealm.mobile.core.data.notification.NotificationRepository
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.feature.inbox.feed.inboxNotice
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InboxUnreadRepositoryTest {
    private val api = FakeNotificationApi()

    private fun repository() = InboxUnreadRepository(api)

    @Test
    fun twoInstallationsShareTheSameUnreadState() = runTest {
        val row = inboxNotice("social-1")
        var read = true
        api.onSocialUnread = {
            assertEquals(row.id, it)
            read = false
        }

        api.onSocialRead = {
            assertEquals(row.id, it)
            read = true
        }

        api.onInbox = { _, _, _ ->
            SocialInboxResponse(listOf(row.copy(read = read)), null, if (read) 0 else 1)
        }

        val first = repository()
        val second = repository()
        assertTrue(second.page(false, null).items.single().read)
        first.markUnread(listOf(row.id))
        assertEquals(1L, second.page(true, null).unreadCount)
        assertFalse(second.page(false, null).items.single().read)
        second.acknowledge(listOf(row.id))
        assertEquals(0L, first.page(false, null).unreadCount)
        assertTrue(first.page(false, null).items.single().read)
    }

    @Test
    fun aMixedGroupPreservesBothKeyNamespaces() = runTest {
        val receipts = mutableListOf<String>()
        api.onSocialRead = { receipts += it }

        val inbox = repository()
        inbox.acknowledge(listOf("social-5", "bell-5"))
        assertEquals(listOf("social-5", "bell-5"), receipts)
        api.onMarkAllRead = { receipts.clear() }
        inbox.acknowledge(null)
        assertTrue(receipts.isEmpty())
    }

    @Test
    fun aGroupPastTheLimitOfTheServerGoesInSeveralWrites() = runTest {
        val sizes = mutableListOf<Int>()
        val limited = object : SocialInboxApi by api {
            override suspend fun readGroup(keys: List<String>) {
                sizes += keys.size
            }

            override suspend fun unreadGroup(keys: List<String>) {
                sizes += keys.size
            }
        }

        val inbox = InboxUnreadRepository(limited)
        val keys = (1..120).map { "social-$it" }
        inbox.acknowledge(keys)
        inbox.markUnread(keys)

        assertEquals(listOf(100, 20, 100, 20), sizes)
    }

    @Test
    fun hiddenAndAlreadyUnreadTargetsNeverInflateTheBadge() = runTest {
        api.onInbox = { _, _, _ -> SocialInboxResponse(emptyList(), null, 1) }

        val inbox = repository()
        inbox.markUnread(listOf("social-1"))
        inbox.markUnread(listOf("social-1"))

        val page = inbox.page(false, null)

        assertEquals(1L, page.unreadCount)
        assertTrue(page.items.isEmpty())
        assertEquals(null, page.nextCursor)
    }

    @Test
    fun filteringUsesOneServerPageEvenWhenTheUserMarkedOlderRowsUnread() = runTest {
        var calls = 0
        api.onInbox = { unread, cursor, _ ->
            calls++
            assertTrue(unread)
            assertEquals("next", cursor)
            SocialInboxResponse(emptyList(), null, 2)
        }

        val inbox = repository()
        inbox.markUnread(listOf("bell-7"))
        assertEquals(2L, inbox.page(true, "next").unreadCount)
        assertEquals(1, calls)
    }

    @Test
    fun aReadThatMarksNothingKeepsTheInboxCountWithoutAskingIt() = runTest {
        var pages = 0
        api.onInbox = { _, _, _ ->
            pages++
            SocialInboxResponse(emptyList(), null, 9)
        }

        api.onMarkCommentRead = { _, _ -> NotificationReadResponse(0, 2) }

        val notifications = NotificationRepository(api, repository())
        notifications.unreadCount()

        val result = notifications.markCommentRead(SourceKind.CHAPTER_COMMENT, 70)

        assertEquals(ApiResult.Success(NotificationReadResponse(0, 9)), result)
        assertEquals(9L, notifications.unread.value)
        assertEquals(1, pages)
    }

    @Test
    fun aReadThatMarksANotificationTakesTheInboxCountNotTheBellCountOfTheAnswer() = runTest {
        api.onInbox = { _, _, _ -> SocialInboxResponse(emptyList(), null, 8) }
        api.onMarkCommentRead = { _, _ -> NotificationReadResponse(1, 2) }

        val notifications = NotificationRepository(api, repository())

        val result = notifications.markCommentRead(SourceKind.CHAPTER_COMMENT, 4)

        assertEquals(ApiResult.Success(NotificationReadResponse(1, 8)), result)
        assertEquals(8L, notifications.unread.value)
    }

    @Test
    fun readingACommentClearsOnlyItsNoticesAfterTheServerAcceptsTheRead() = runTest {
        val notifications = NotificationRepository(api, repository())
        api.onMarkCommentRead = { _, _ -> throw IOException("offline") }
        assertTrue(notifications.markCommentRead(SourceKind.CHAPTER_COMMENT, 2) is ApiResult.Error)
        api.onMarkCommentRead = { kind, id ->
            assertEquals(SourceKind.CHAPTER_COMMENT, kind)
            assertEquals(2L, id)
            NotificationReadResponse(1, 0)
        }

        assertEquals(ApiResult.Success(NotificationReadResponse(1, 0)),
            notifications.markCommentRead(SourceKind.CHAPTER_COMMENT, 2))
    }
}
