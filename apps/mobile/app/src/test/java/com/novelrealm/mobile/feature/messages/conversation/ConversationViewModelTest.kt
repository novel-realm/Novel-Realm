package com.novelrealm.mobile.feature.messages.conversation

import androidx.lifecycle.SavedStateHandle
import com.novelrealm.client.api.DirectConversationApi
import com.novelrealm.client.api.DirectMessageApi
import com.novelrealm.client.api.MessagingCandidateApi
import com.novelrealm.client.model.ConversationStatus
import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.DirectMessagePageResponse
import com.novelrealm.client.model.DirectMessageRequest
import com.novelrealm.client.model.DirectMessageResponse
import com.novelrealm.client.model.MessagingCandidateResponse
import com.novelrealm.client.model.MessagingReach
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.account.FakeProfileApi
import com.novelrealm.mobile.core.data.account.MemberApiFixture
import com.novelrealm.mobile.core.data.account.user
import com.novelrealm.mobile.core.data.account.userRepository
import com.novelrealm.mobile.core.data.anchor.refusal
import com.novelrealm.mobile.core.data.discussion.DiscussionComposerStore
import com.novelrealm.mobile.core.data.discussion.FakeGifApi
import com.novelrealm.mobile.core.data.discussion.GifRepository
import com.novelrealm.mobile.core.data.discussion.signedInGifFavorites
import com.novelrealm.mobile.core.data.messages.ConversationRepository
import com.novelrealm.mobile.core.data.messages.MessageDirectoryRepository
import com.novelrealm.mobile.core.data.messages.MessageRepository
import com.novelrealm.mobile.core.data.messages.MessagingLiveRepository
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.data.session.TokenStore
import com.novelrealm.mobile.feature.messages.draft.MessageDraft
import com.novelrealm.mobile.feature.messages.draft.PendingMessage
import com.novelrealm.mobile.testing.InMemorySharedPreferences
import com.novelrealm.mobile.testing.InMemoryTokenVault
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.unusedApi
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ConversationViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val open = DirectConversationResponse(archived = false, id = 8, lastMessage = null,
        member = DirectMemberResponse(avatarUrl = null, id = 2, pseudo = "Margaux"), muted = false, pinned = false,
        status = ConversationStatus.ACTIVE, unreadCount = 0)
    private val closed = open.copy(closed = true)
    private val received = PendingMessage.from(MessageDraft("Go away")).bubble(open.id, open.member.id)
        .copy(id = 5, clientId = null)
    private val draft = MessageDraft("Hello")
    private val saved = SavedStateHandle(mapOf("conversationId" to open.id, "draft" to Json.encodeToString(draft)))
    private var remote = open

    /** A server that refuses every write, as for a member who has just been blocked. */
    private val conversations = object : DirectConversationApi by unusedApi<DirectConversationApi>() {
        override suspend fun conversation(id: Long) = remote

        override suspend fun accept(id: Long) { throw refusal(HTTP_FORBIDDEN, "RECIPIENT_REFUSES_MESSAGES") }
    }

    private val messages = object : DirectMessageApi by unusedApi<DirectMessageApi>() {
        override suspend fun messages(id: Long, before: Long?, after: Long?, limit: Int?) =
            DirectMessagePageResponse(afterCursor = received.id, beforeCursor = null, items = listOf(received))

        override suspend fun send(id: Long, directMessageRequest: DirectMessageRequest): DirectMessageResponse =
            throw refusal(HTTP_FORBIDDEN, "RECIPIENT_REFUSES_MESSAGES")
    }

    @Test
    fun aSendRefusedAfterABlockClosesTheConversationAndKeepsTheMessage() {
        val model = opened()
        assertTrue(model.uiState.value.canWrite)

        remote = closed
        model.onAction(ConversationAction.Send)

        val state = model.uiState.value
        assertEquals(R.string.messages_conversation_closed, state.readOnlyNotice)
        assertFalse(state.canWrite)
        assertFalse(state.closedToYou)
        assertNull(state.profile)
        assertEquals(listOf(received), state.messages)
        assertEquals("Hello", state.pending.single().draft.text)
        assertTrue(state.pending.single().failed)
    }

    @Test
    fun anUnsentDraftOutlivesAClosureLearnedFromARefresh() {
        val model = opened()

        remote = closed
        model.onAction(ConversationAction.Refresh)

        assertFalse(model.uiState.value.canWrite)
        assertEquals(draft, model.uiState.value.draft)
        assertEquals(draft, Json.decodeFromString<MessageDraft>(checkNotNull(saved["draft"])))

        remote = open
        model.onAction(ConversationAction.Refresh)

        assertTrue(model.uiState.value.canWrite)
        assertEquals(draft, model.uiState.value.draft)
        assertNotNull(model.uiState.value.profile)
    }

    @Test
    fun acceptingARequestWhoseSenderHasSinceBlockedTheViewerClosesIt() {
        remote = open.copy(status = ConversationStatus.INCOMING_REQUEST)

        val model = opened()

        remote = remote.copy(closed = true)
        model.onAction(ConversationAction.Decide(accept = true))

        val state = model.uiState.value
        assertTrue(state.incoming)
        assertEquals(R.string.messages_conversation_closed, state.readOnlyNotice)
        assertEquals(1, state.notices.size)
        assertFalse(state.busy)
        assertNull(state.exit)
    }

    private fun opened(): ConversationViewModel {
        val scope = CoroutineScope(main.dispatcher)
        val members = MemberApiFixture()
        val profiles = FakeProfileApi().apply { onMe = { user(id = 1, pseudo = "Alice") } }
        val session = SessionStore(TokenStore(InMemoryTokenVault()) { InMemorySharedPreferences() })
        val candidates = object : MessagingCandidateApi by unusedApi<MessagingCandidateApi>() {
            override suspend fun candidate(memberId: Long) = MessagingCandidateResponse(bio = null,
                commonNovels = null, conversationId = open.id, following = false, followsYou = false,
                member = open.member, reach = MessagingReach.OPEN)
        }

        val directory = MessageDirectoryRepository(candidates, unusedApi(), members.relationships, profiles, session,
            members.members)
        val composer = DiscussionComposerStore(userRepository(), GifRepository(FakeGifApi()), scope,
            signedInGifFavorites())
        val live = MessagingLiveRepository(unusedApi(), emptyFlow(), Json, scope)

        return ConversationViewModel(ConversationRepository(conversations), live,
            MessageRepository(messages, unusedApi()), directory, composer, saved)
            .also { it.onAction(ConversationAction.Refresh) }
    }
}
