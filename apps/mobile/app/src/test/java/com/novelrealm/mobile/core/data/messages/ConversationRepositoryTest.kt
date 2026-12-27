package com.novelrealm.mobile.core.data.messages

import com.novelrealm.client.api.DirectConversationApi
import com.novelrealm.client.api.DirectConversationApi.FilterConversations
import com.novelrealm.client.model.CursorPageResponseDirectConversationResponse
import com.novelrealm.mobile.core.data.messagecache.CachedConversation
import com.novelrealm.mobile.core.data.messagecache.CachedInbox
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.testing.unusedApi
import kotlinx.coroutines.test.runTest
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
    fun aNewlyVeiledMailboxPreviewProtectsTheSameMessageOnAnOfflineRestart() = runTest {
        val cache = messagingCache(folder.root)
        val page = conversationWithSharedPost(chat(1))
        val last = page.messages.first()
        val old = page.chat.copy(lastMessage = last)
        val hidden = last.copy(text = null, post = last.post?.copy(excerpt = null, spoilerHidden = true),
            spoilerHidden = true)
        val remote = object : DirectConversationApi by api {
            override suspend fun conversations(filter: FilterConversations?, q: String?, cursor: String?, limit: Int?) =
                CursorPageResponseDirectConversationResponse(listOf(old.copy(lastMessage = hidden)), null)
        }

        cache.saveConversation(page.copy(chat = old, messages = listOf(last)))

        ConversationRepository(remote, cache).list(Mailbox.Inbox)

        val offline = checkNotNull(cache.conversation(old.id))
        assertEquals(hidden, offline.chat.lastMessage)
        assertEquals(listOf(hidden), offline.initialMessages())
    }

    @Test
    fun aWithdrawalSeenInTheConversationAlsoReplacesTheCachedInboxPreview() = runTest {
        val cache = messagingCache(folder.root)
        val page = conversationWithSharedPost(chat(1))
        val last = page.messages.last()
        val old = page.chat.copy(lastMessage = last)
        val removed = last.copy(removed = true, text = null, post = null, reply = null)
        val remote = object : DirectConversationApi by api {
            override suspend fun conversation(id: Long) = old.copy(lastMessage = removed)
        }

        cache.saveInbox(CachedInbox(listOf(old)))
        cache.saveConversation(page.copy(chat = old))

        ConversationRepository(remote, cache).get(old.id)

        assertEquals(removed, cache.inbox()?.rows?.single()?.lastMessage)
        assertEquals(listOf(page.messages.first(), removed), cache.conversation(old.id)?.initialMessages())
    }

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
        val cache = messagingCache(folder.root) { account }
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
        val cache = messagingCache(folder.root)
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
    fun aDeletedConversationNoLongerDrawsAtTheNextColdStart() = runTest {
        val cache = messagingCache(folder.root)
        val remote = object : DirectConversationApi by unusedApi<DirectConversationApi>() {
            override suspend fun delete(id: Long) = Unit
        }

        cache.saveInbox(CachedInbox(listOf(chat(1), chat(2)), next = "second"))
        cache.saveConversation(CachedConversation(chat(1), emptyList()))

        ConversationRepository(remote, cache).delete(1)

        assertEquals(CachedInbox(listOf(chat(2)), next = "second"), cache.inbox())
        assertEquals(null, cache.conversation(1))
    }
}
