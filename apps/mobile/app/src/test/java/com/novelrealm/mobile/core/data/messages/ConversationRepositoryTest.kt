package com.novelrealm.mobile.core.data.messages

import com.novelrealm.client.api.DirectConversationApi
import com.novelrealm.client.api.DirectConversationApi.FilterConversations
import com.novelrealm.client.model.ConversationStatus
import com.novelrealm.client.model.CursorPageResponseDirectConversationResponse
import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.mobile.core.data.messagecache.CachedConversation
import com.novelrealm.mobile.core.data.messagecache.CachedInbox
import com.novelrealm.mobile.core.data.messagecache.MessagingCacheStore
import com.novelrealm.mobile.core.data.messagecache.readOnly
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.testing.unusedApi
import java.io.File
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ConversationRepositoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val cursors = mutableListOf<String?>()

    /** Three pages of two conversations, the cursor naming the next page. */
    private val api = object : DirectConversationApi by unusedApi<DirectConversationApi>() {
        override suspend fun conversations(filter: FilterConversations?, q: String?, cursor: String?, limit: Int?):
            CursorPageResponseDirectConversationResponse {
            cursors += cursor

            val page = cursor?.toInt() ?: 0
            val items = listOf(chat(page * 2L + 1), chat(page * 2L + 2))

            return CursorPageResponseDirectConversationResponse(items = items,
                nextCursor = (page + 1).takeIf { it < 3 }?.toString())
        }
    }

    private val repository = ConversationRepository(api)

    @Test
    fun aRefreshReadsAgainThePagesTheListAlreadyShowedAndStopsAtTheEnd() = runTest {
        val two = repository.firstPages(Mailbox.Inbox, "", depth = 2) as ApiResult.Success

        assertEquals(listOf(1L, 2L, 3L, 4L), two.data.items.map { it.id })
        assertEquals("2", two.data.nextCursor)

        cursors.clear()

        val all = repository.firstPages(Mailbox.Inbox, "", depth = 5) as ApiResult.Success

        assertEquals(listOf(null, "1", "2"), cursors)
        assertEquals(null, all.data.nextCursor)
    }

    @Test
    fun learningThatAPeerLeftAlsoUpdatesTheOfflineMailboxAndHistoryOfThisAccount() = runTest {
        var account = 10L
        val cache = MessagingCacheStore(folder.root, { account }, Json, StandardTestDispatcher(testScheduler))
        val old = chat(1)
        val former = old.copy(member = old.member.copy(deleted = true, pseudo = "Deleted account"))
        val other = chat(2).copy(member = old.member.copy(id = 3))
        val remote = object : DirectConversationApi by unusedApi<DirectConversationApi>() {
            override suspend fun conversation(id: Long) = former
        }

        cache.saveInbox(CachedInbox(listOf(old, other)))
        cache.saveConversation(CachedConversation(old, emptyList(), before = 91))
        account = 11L
        cache.saveInbox(CachedInbox(listOf(other)))
        account = 10L

        ConversationRepository(remote, cache).get(old.id)

        assertEquals(listOf(former, other), cache.inbox()?.rows)
        assertEquals(CachedConversation(former, emptyList(), before = 91), cache.conversation(old.id))
        account = 11L
        assertEquals(listOf(other), cache.inbox()?.rows)
    }

    @Test
    fun learningThatAPeerBlockedTheViewerClosesTheOfflineMailboxAndHistoryToo() = runTest {
        val cache = MessagingCacheStore(folder.root, { 10L }, Json, StandardTestDispatcher(testScheduler))
        val old = chat(1).copy(member = chat(1).member.copy(avatarUrl = "/avatars/2"))
        val closed = chat(1).copy(closed = true)
        val left = closed.copy(member = closed.member.copy(deleted = true))
        var remote = closed
        val conversations = object : DirectConversationApi by unusedApi<DirectConversationApi>() {
            override suspend fun conversation(id: Long) = remote
        }

        cache.saveInbox(CachedInbox(listOf(old, chat(2))))
        cache.saveConversation(CachedConversation(old, emptyList(), before = 91))

        ConversationRepository(conversations, cache).get(old.id)

        assertEquals(listOf(closed, chat(2)), cache.inbox()?.rows)
        assertEquals(CachedConversation(closed, emptyList(), before = 91), cache.conversation(old.id))

        remote = left
        ConversationRepository(conversations, cache).get(old.id)

        assertEquals(listOf(left, chat(2)), cache.inbox()?.rows)
        assertEquals(left, cache.conversation(old.id)?.chat)
    }

    @Test
    fun aMailboxKeptBeforeConversationsCouldCloseStillOpens() = runTest {
        val cache = MessagingCacheStore(folder.root, { 10L }, Json, StandardTestDispatcher(testScheduler))
        File(folder.newFolder("10"), "inbox.json").writeText("""{"rows":[${row(1, false)},${row(2, true)}]}""")

        val rows = cache.inbox()?.rows.orEmpty()

        assertEquals(listOf(1L, 2L), rows.map { it.id })
        assertEquals(listOf(false, false), rows.map { it.closed })
        assertEquals(listOf(false, true), rows.map { it.readOnly })
    }

    @Test
    fun aDeletedConversationNoLongerDrawsAtTheNextColdStart() = runTest {
        val cache = MessagingCacheStore(folder.root, { 10L }, Json, StandardTestDispatcher(testScheduler))
        val remote = object : DirectConversationApi by unusedApi<DirectConversationApi>() {
            override suspend fun delete(id: Long) = Unit
        }

        cache.saveInbox(CachedInbox(listOf(chat(1), chat(2)), next = "second"))
        cache.saveConversation(CachedConversation(chat(1), emptyList()))

        ConversationRepository(remote, cache).delete(1)

        assertEquals(CachedInbox(listOf(chat(2)), next = "second"), cache.inbox())
        assertEquals(null, cache.conversation(1))
    }

    private fun row(id: Long, deleted: Boolean) = """{"archived":false,"id":$id,"lastMessage":null,"member":{
        "avatarUrl":null,"deleted":$deleted,"id":2,"pseudo":"Reader"},"muted":false,"pinned":false,
        "status":"ACTIVE","unreadCount":0}"""

    private fun chat(id: Long) = DirectConversationResponse(archived = false, id = id, lastMessage = null,
        member = DirectMemberResponse(avatarUrl = null, id = 2, pseudo = "Reader"), muted = false, pinned = false,
        status = ConversationStatus.ACTIVE, unreadCount = 0)
}
