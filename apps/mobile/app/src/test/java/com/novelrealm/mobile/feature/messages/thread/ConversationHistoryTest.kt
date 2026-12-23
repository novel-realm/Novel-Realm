package com.novelrealm.mobile.feature.messages.thread

import com.novelrealm.client.api.DirectConversationApi
import com.novelrealm.client.api.DirectMessageApi
import com.novelrealm.client.model.ConversationStatus
import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.DirectMessagePageResponse
import com.novelrealm.client.model.EventKind
import com.novelrealm.client.model.MessageKind
import com.novelrealm.client.model.MessagePostResponse
import com.novelrealm.client.model.MessageShareResponse
import com.novelrealm.client.model.MessagingReach
import com.novelrealm.client.model.MessagingStreamResponse
import com.novelrealm.mobile.core.data.messagecache.CachedConversation
import com.novelrealm.mobile.core.data.messagecache.MessagingCacheStore
import com.novelrealm.mobile.core.data.messageoutbox.MessageDraft
import com.novelrealm.mobile.core.data.messageoutbox.PendingMessage
import com.novelrealm.mobile.core.data.messages.ConversationRepository
import com.novelrealm.mobile.core.data.messages.MessageRepository
import com.novelrealm.mobile.feature.messages.conversation.ConversationUiState
import com.novelrealm.mobile.testing.unusedApi
import java.io.IOException
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val PAGE = 2

class ConversationHistoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val chat = DirectConversationResponse(archived = false, id = 1, lastMessage = null,
        member = DirectMemberResponse(avatarUrl = null, id = 2, pseudo = "Reader"), muted = false, pinned = false,
        status = ConversationStatus.ACTIVE, unreadCount = 0)
    private val quote = MessageShareResponse(0, 17, 1, null, null, 5, null, "Book", 42, "Private passage",
        spoiler = true, spoilerHidden = false)
    private val revealed = PendingMessage.from(MessageDraft(kind = MessageKind.QUOTE, share = quote))
        .bubble(chat.id, chat.member.id).copy(id = 9, clientId = null)
    private val hidden = revealed.copy(share = quote.copy(blockIndex = null, chapterId = null, quoteId = null,
        quoteText = null, spoilerHidden = true))
    private val ordinary = revealed.copy(id = 10, share = quote.copy(quoteId = 43, quoteText = "Open", spoiler = false))
    private val post = MessagePostResponse(author = null, available = true, bookTitle = "Book",
        excerpt = "The queen dies", postId = 3, spoiler = false, spoilerHidden = false, thumbnailUrl = null)
    private val openPost = revealed.copy(id = 11, kind = MessageKind.POST, share = null, post = post)
    private val veiledPost = openPost.copy(post = post.copy(spoilerHidden = true, excerpt = null))
    private var state = ConversationUiState()
    private var remote = chat
    private var page = listOf(hidden, ordinary)
    private val asked = mutableListOf<Long?>()
    private var offline = false
    private val conversations = object : DirectConversationApi by unusedApi<DirectConversationApi>() {
        override suspend fun conversation(id: Long) = remote
    }

    private val messages = object : DirectMessageApi by unusedApi<DirectMessageApi>() {
        override suspend fun messages(id: Long, before: Long?, after: Long?, limit: Int?): DirectMessagePageResponse {
            asked += before

            if (offline) throw IOException("offline")

            val rows = page.filter { before == null || it.id < before }.takeLast(PAGE)

            return DirectMessagePageResponse(afterCursor = rows.last().id,
                beforeCursor = rows.first().id.takeIf { it > page.first().id }, items = rows)
        }

        override suspend fun message(id: Long, messageId: Long, reveal: Boolean?) =
            if (reveal == true) listOf(revealed, openPost).first { it.id == messageId } else hidden
    }

    @Test
    fun refreshingARevealedQuoteKeepsItVisibleOnlyInTheOpenConversation() = runTest {
        val cache = MessagingCacheStore(folder.root, { 7L }, Json, StandardTestDispatcher(testScheduler))
        val history = history(cache)
        state = ConversationUiState(chat = chat, messages = listOf(revealed, ordinary), revealed = setOf(revealed.id))

        history.refresh()

        assertEquals(listOf(revealed, ordinary), state.messages)
        assertEquals(setOf(revealed.id), state.revealed)
        assertEquals(listOf(hidden, ordinary), cache.conversation(chat.id)?.messages)
    }

    @Test
    fun refreshingARevealedPostKeepsItVisibleWhileTheConversationIsOpen() = runTest {
        val cache = MessagingCacheStore(folder.root, { 7L }, Json, StandardTestDispatcher(testScheduler))
        page = listOf(veiledPost, ordinary)
        state = ConversationUiState(chat = chat, messages = listOf(openPost), revealed = setOf(openPost.id))

        history(cache).refresh()

        assertEquals(listOf(openPost, ordinary), state.messages)
        assertEquals(setOf(openPost.id), state.revealed)
        assertEquals(listOf(veiledPost, ordinary), cache.conversation(chat.id)?.messages)
    }

    @Test
    fun aLegacyCacheVeilsIncomingExcerptsUntilTheServerChecksTheMark() = runTest {
        val cache = MessagingCacheStore(folder.root, { 7L }, Json, StandardTestDispatcher(testScheduler))
        val mine = ordinary.copy(id = 11, senderId = 7)
        cache.saveConversation(CachedConversation(chat, listOf(ordinary, mine)))

        val history = history(cache)
        history.cached()

        assertEquals(true, state.messages.first().share?.spoiler)
        assertEquals(mine, state.messages.last())

        history.refresh()

        assertEquals(ordinary, state.messages.last())
    }

    @Test
    fun reopeningOfflineKeepsTheOriginalVeilAndTheOrdinaryExcerpt() = runTest {
        val cache = MessagingCacheStore(folder.root, { 7L }, Json, StandardTestDispatcher(testScheduler))
        state = ConversationUiState(chat = chat, messages = listOf(revealed), revealed = setOf(revealed.id))
        history(cache).refresh()

        state = ConversationUiState()
        history(cache).cached()

        assertEquals(emptySet<Long>(), state.revealed)
        assertEquals(true, state.messages.first().share?.spoilerHidden)
        assertNull(state.messages.first().share?.quoteText)
        assertEquals(ordinary, state.messages.last())
    }

    @Test
    fun aRefreshClosesTheConversationOfAPeerWhoBlockedTheViewerAndKeepsWhatWasReceived() = runTest {
        val cache = MessagingCacheStore(folder.root, { 7L }, Json, StandardTestDispatcher(testScheduler))
        state = ConversationUiState(chat = chat, messages = listOf(ordinary), reach = MessagingReach.CLOSED,
            typing = true)
        remote = chat.copy(closed = true)

        history(cache).refresh()

        assertTrue(state.readOnly)
        assertFalse(state.canWrite)
        assertFalse(state.closedToYou)
        assertFalse(state.typing)
        assertNull(state.reach)
        assertEquals(listOf(hidden, ordinary), state.messages)
        assertEquals(remote, cache.conversation(chat.id)?.chat)
    }

    /** Three pages of messages, all on the screen of a member who went back to the first. */
    private fun scrolledBack(): ConversationHistory {
        page = (1L..6L).map { ordinary.copy(id = it) }
        state = ConversationUiState(chat = chat, messages = page)

        return history(MessagingCacheStore(folder.root, { 7L }, Json, UnconfinedTestDispatcher()))
    }

    private fun changed(kind: EventKind, message: Long? = null) =
        MessagingStreamResponse(chat.id, null, kind, message, null)

    @Test
    fun aMessageThatArrivesFarFromTheEndReadsTheNewestPageOnly() = runTest {
        val history = scrolledBack()
        page = page + ordinary.copy(id = 7)

        history.refresh(setOf(changed(EventKind.MESSAGE, 7), changed(EventKind.RECEIPT, 2)))

        assertEquals(listOf<Long?>(null), asked)
        assertEquals((1L..7L).toList(), state.messages.map { it.id })
        assertNull(state.before)
    }

    @Test
    fun aChangeOlderThanTheNewestPageOrAReconnectionReadsEveryPageShown() = runTest {
        val history = scrolledBack()
        page = page.map { if (it.id == 2L) it.copy(text = "Edited") else it }

        history.refresh(setOf(changed(EventKind.UPDATED, 2)))

        assertEquals("Edited", state.messages[1].text)
        assertEquals(listOf(null, 5L, 3L), asked)

        asked.clear()
        page = page.drop(1)
        history.refresh(setOf(changed(EventKind.REFRESH)))

        assertEquals(listOf(null, 5L, 3L), asked)
        assertEquals((2L..6L).toList(), state.messages.map { it.id })
    }

    @Test
    fun moreNewMessagesThanAPageHoldsLeaveNoHole() = runTest {
        val history = scrolledBack()
        page = page + (7L..9L).map { ordinary.copy(id = it) }

        history.refresh(setOf(changed(EventKind.MESSAGE, 8), changed(EventKind.MESSAGE, 9)))

        assertEquals((1L..9L).toList(), state.messages.map { it.id })
    }

    @Test
    fun aChangeWhoseReadingFailedArrivesWithTheNextOne() = runTest {
        val history = scrolledBack()
        page = page.map { if (it.id == 2L) it.copy(text = "Edited") else it }
        offline = true
        history.refresh(setOf(changed(EventKind.UPDATED, 2)))
        assertNotNull(state.error)

        offline = false
        page = page + ordinary.copy(id = 7)
        history.refresh(setOf(changed(EventKind.MESSAGE, 7)))

        assertEquals("Edited", state.messages[1].text)
        assertEquals((1L..7L).toList(), state.messages.map { it.id })
    }

    @Test
    fun aMessageTheMemberSentDoesNotHideThoseThatCameBeforeIt() = runTest {
        val history = scrolledBack()
        page = page + (7L..9L).map { ordinary.copy(id = it) }
        state = state.copy(messages = state.messages + ordinary.copy(id = 9))

        history.refresh(changeTo(chat.id, 9))

        assertEquals((1L..9L).toList(), state.messages.map { it.id })
    }

    private fun history(cache: MessagingCacheStore) = ConversationHistory(
        ConversationUpdates({ state }, { state = it(state) }),
        ConversationRepository(conversations, cache),
        MessageRepository(messages, unusedApi()),
        ConversationAddress(chat.id, chat.member.id),
    )
}
