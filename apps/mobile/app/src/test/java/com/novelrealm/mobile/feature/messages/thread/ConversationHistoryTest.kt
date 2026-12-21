package com.novelrealm.mobile.feature.messages.thread

import com.novelrealm.client.api.DirectConversationApi
import com.novelrealm.client.api.DirectMessageApi
import com.novelrealm.client.model.ConversationStatus
import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.DirectMessagePageResponse
import com.novelrealm.client.model.MessageKind
import com.novelrealm.client.model.MessageShareResponse
import com.novelrealm.client.model.MessagingReach
import com.novelrealm.mobile.core.data.messagecache.CachedConversation
import com.novelrealm.mobile.core.data.messagecache.MessagingCacheStore
import com.novelrealm.mobile.core.data.messages.ConversationRepository
import com.novelrealm.mobile.core.data.messages.MessageRepository
import com.novelrealm.mobile.feature.messages.conversation.ConversationUiState
import com.novelrealm.mobile.feature.messages.draft.MessageDraft
import com.novelrealm.mobile.feature.messages.draft.PendingMessage
import com.novelrealm.mobile.testing.unusedApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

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
    private var state = ConversationUiState()
    private var remote = chat
    private val conversations = object : DirectConversationApi by unusedApi<DirectConversationApi>() {
        override suspend fun conversation(id: Long) = remote
    }

    private val messages = object : DirectMessageApi by unusedApi<DirectMessageApi>() {
        override suspend fun messages(id: Long, before: Long?, after: Long?, limit: Int?) =
            DirectMessagePageResponse(afterCursor = ordinary.id, beforeCursor = null, items = listOf(hidden, ordinary))

        override suspend fun message(id: Long, messageId: Long, reveal: Boolean?) =
            if (messageId == hidden.id && reveal == true) revealed else hidden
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
        state = ConversationUiState(chat = chat, messages = listOf(ordinary), reach = MessagingReach.OPEN,
            typing = true, refused = true)
        remote = chat.copy(closed = true)

        history(cache).refresh()

        assertTrue(state.readOnly)
        assertFalse(state.canWrite)
        assertFalse(state.refused)
        assertFalse(state.typing)
        assertNull(state.reach)
        assertEquals(listOf(hidden, ordinary), state.messages)
        assertEquals(remote, cache.conversation(chat.id)?.chat)
    }

    private fun history(cache: MessagingCacheStore) = ConversationHistory(
        ConversationUpdates({ state }, { state = it(state) }),
        ConversationRepository(conversations, cache),
        MessageRepository(messages, unusedApi()),
        ConversationAddress(chat.id, chat.member.id),
    )
}
