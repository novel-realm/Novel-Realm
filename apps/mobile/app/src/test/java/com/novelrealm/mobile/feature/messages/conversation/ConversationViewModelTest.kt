package com.novelrealm.mobile.feature.messages.conversation

import androidx.lifecycle.SavedStateHandle
import com.novelrealm.client.api.DirectConversationApi
import com.novelrealm.client.api.DirectMessageApi
import com.novelrealm.client.api.MessagingCandidateApi
import com.novelrealm.client.model.ConversationStatus
import com.novelrealm.client.model.DirectConversationRequest
import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.DirectMessagePageResponse
import com.novelrealm.client.model.DirectMessageRequest
import com.novelrealm.client.model.DirectMessageResponse
import com.novelrealm.client.model.DirectReactionRequest
import com.novelrealm.client.model.GifAvailabilityResponse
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
import com.novelrealm.mobile.core.data.live.LiveSignal
import com.novelrealm.mobile.core.data.live.ServerSentEvent
import com.novelrealm.mobile.core.data.messageoutbox.MessageDraft
import com.novelrealm.mobile.core.data.messageoutbox.MessageOutboxFixture
import com.novelrealm.mobile.core.data.messageoutbox.PendingMessage
import com.novelrealm.mobile.core.data.messageoutbox.of
import com.novelrealm.mobile.core.data.messages.ConversationRepository
import com.novelrealm.mobile.core.data.messages.MessageDirectoryRepository
import com.novelrealm.mobile.core.data.messages.MessagingLiveRepository
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.data.session.TokenStore
import com.novelrealm.mobile.core.data.messages.ConversationServices
import com.novelrealm.mobile.testing.InMemorySharedPreferences
import com.novelrealm.mobile.testing.InMemoryTokenVault
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.unusedApi
import java.io.IOException
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.advanceTimeBy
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

class ConversationViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    @get:Rule val folder = TemporaryFolder()

    private val open = DirectConversationResponse(archived = false, id = 8, lastMessage = null,
        member = DirectMemberResponse(avatarUrl = null, id = 2, pseudo = "Margaux"), muted = false, pinned = false,
        status = ConversationStatus.ACTIVE, unreadCount = 0)
    private val closed = open.copy(closed = true)
    private val received = PendingMessage.from(MessageDraft("Go away")).bubble(open.id, open.member.id)
        .copy(id = 5, clientId = null)
    private val draft = MessageDraft("Hello")
    private val saved = SavedStateHandle(mapOf("conversationId" to open.id))
    private var thread = listOf(received)
    private val asked = mutableListOf<Long?>()
    private var remote = open
    private var reach = MessagingReach.OPEN
    private var reads = 0
    private val gifs = FakeGifApi()
    private val connection = MutableSharedFlow<LiveSignal>()
    private var beforeCandidate: suspend () -> Unit = {}
    private val outbox by lazy {
        MessageOutboxFixture(CoroutineScope(main.dispatcher), folder.root, messages).outbox()
            .also { kept -> kept.change(open.id) { it.copy(draft = draft) } }
    }

    /** A server that refuses every write, as for a member who has just been blocked. */
    private val conversations = object : DirectConversationApi by unusedApi<DirectConversationApi>() {
        override suspend fun conversation(id: Long) = remote

        override suspend fun callOpen(
            directConversationRequest: DirectConversationRequest,
        ): DirectConversationResponse {
            if (reach == MessagingReach.CLOSED) throw refusal(HTTP_FORBIDDEN, "RECIPIENT_REFUSES_MESSAGES")

            return remote
        }

        override suspend fun accept(id: Long) { throw refusal(HTTP_FORBIDDEN, "RECIPIENT_REFUSES_MESSAGES") }
    }

    private val messages = object : DirectMessageApi by unusedApi<DirectMessageApi>() {
        override suspend fun messages(id: Long, before: Long?, after: Long?, limit: Int?): DirectMessagePageResponse {
            asked += before

            val row = thread.last { before == null || it.id < before }

            return DirectMessagePageResponse(row.id, row.id.takeIf { row != thread.first() }, listOf(row))
        }

        override suspend fun react(id: Long, messageId: Long, directReactionRequest: DirectReactionRequest) = Unit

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
        assertEquals(draft, outbox.unsent.value.of(open.id).draft)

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

    @Test
    fun aDraftLeftInTheConversationIsThereWhenItOpensAgain() {
        val model = opened()

        model.onAction(ConversationAction.Text("Hello again"))

        assertEquals("Hello again", opened().uiState.value.draft.text)
    }

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun theFieldFollowsAnAudienceChangeWhileTheWriterKeepsTheDraft() = runTest(main.dispatcher) {
        val model = opened()
        model.onAction(ConversationAction.Start)

        reach = MessagingReach.CLOSED
        connection.emit(LiveSignal.Received(ServerSentEvent("messaging",
            """{"conversationId":8,"expiresAt":null,"kind":"CONVERSATION","messageId":null,"typing":null}""")))
        advanceTimeBy(1.seconds)
        assertFalse(model.uiState.value.canWrite)
        assertEquals(draft, model.uiState.value.draft)

        reach = MessagingReach.OPEN
        connection.emit(LiveSignal.Opened)
        advanceTimeBy(1.seconds)
        model.onAction(ConversationAction.Stop)

        assertTrue(model.uiState.value.canWrite)
        assertEquals(draft, model.uiState.value.draft)
    }

    @Test
    fun aMemberWhoStoppedTakingMessagesClosesTheFieldAsSoonAsTheConversationShowsAgain() {
        val model = opened()
        assertTrue(model.uiState.value.canWrite)

        model.onAction(ConversationAction.Stop)
        reach = MessagingReach.CLOSED
        model.onAction(ConversationAction.Start)

        val closed = model.uiState.value
        assertTrue(closed.closedToYou)
        assertFalse(closed.canWrite)
        assertTrue(closed.canReact)
        assertEquals(draft, closed.draft)

        model.onAction(ConversationAction.Stop)
        reach = MessagingReach.OPEN
        model.onAction(ConversationAction.Start)

        assertTrue(model.uiState.value.canWrite)
    }

    @Test
    fun theAttachmentDrawerOffersGifsAfterOpeningTheConversationOffline() {
        gifs.onAvailability = { throw IOException("offline") }

        val model = opened()
        assertFalse(model.uiState.value.gifAvailable)

        gifs.onAvailability = { GifAvailabilityResponse(available = true) }
        model.onAction(ConversationAction.Refresh)

        assertTrue(model.uiState.value.gifAvailable)
    }

    @Test
    fun theMemberIsAskedAgainUntilTheServerAnswersThenOncePerVisit() {
        beforeCandidate = { throw IOException("offline") }

        val model = opened()
        assertNull(model.uiState.value.reach)

        beforeCandidate = {}
        model.onAction(ConversationAction.Refresh)
        assertEquals(MessagingReach.OPEN, model.uiState.value.reach)

        val answered = reads
        model.onAction(ConversationAction.Refresh)
        assertEquals(answered, reads)
    }

    @Test
    fun aRefusalEndsOnceTheMemberTakesMessagesAgainWhileTheConversationShows() {
        reach = MessagingReach.CLOSED

        val model = opened()
        assertFalse(model.uiState.value.canWrite)

        reach = MessagingReach.OPEN
        model.onAction(ConversationAction.Refresh)

        assertTrue(model.uiState.value.canWrite)
    }

    @Test
    fun aConversationTheServerRefusedToOpenStillSaysItsFirstMessageIsARequestOnceItOpens() {
        saved["conversationId"] = 0L
        saved["memberId"] = open.member.id
        remote = open.copy(status = ConversationStatus.DRAFT)
        reach = MessagingReach.CLOSED

        val model = opened()
        assertTrue(model.uiState.value.closedToYou)

        reach = MessagingReach.REQUEST
        model.onAction(ConversationAction.Refresh)

        assertTrue(model.uiState.value.canWrite)
        assertTrue(model.uiState.value.firstRequest)
    }

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun aReactionReadsOnlyTheNewestPageOnceWithOrWithoutItsLiveEvent() = runTest(main.dispatcher) {
        thread = (3L..5L).map { received.copy(id = it) }

        val model = opened()
        model.onAction(ConversationAction.Start)
        repeat(2) { model.onAction(ConversationAction.Older) }
        assertEquals(thread, model.uiState.value.messages)

        asked.clear()
        model.onAction(ConversationAction.React(thread.last(), "heart"))
        connection.emit(LiveSignal.Received(ServerSentEvent("messaging",
            """{"conversationId":8,"expiresAt":null,"kind":"UPDATED","messageId":5,"typing":null}""")))
        advanceTimeBy(1.seconds)

        assertEquals(listOf<Long?>(null), asked)
        assertEquals(thread.map { it.id }, model.uiState.value.messages.map { it.id })

        model.onAction(ConversationAction.React(thread.last(), "heart"))
        advanceTimeBy(1.seconds)
        model.onAction(ConversationAction.Stop)

        assertEquals(listOf<Long?>(null, null), asked)
        assertEquals(thread.map { it.id }, model.uiState.value.messages.map { it.id })
    }

    private fun opened(): ConversationViewModel {
        val scope = CoroutineScope(main.dispatcher)
        val members = MemberApiFixture()
        val profiles = FakeProfileApi().apply { onMe = { user(id = 1, pseudo = "Alice") } }
        val session = SessionStore(TokenStore(InMemoryTokenVault()) { InMemorySharedPreferences() })
        val candidates = object : MessagingCandidateApi by unusedApi<MessagingCandidateApi>() {
            override suspend fun candidate(memberId: Long): MessagingCandidateResponse {
                reads++
                beforeCandidate()

                return MessagingCandidateResponse(bio = null, commonNovels = null, conversationId = open.id,
                    following = false, followsYou = false, member = open.member, reach = reach)
            }
        }

        val directory = MessageDirectoryRepository(candidates, unusedApi(), members.relationships, profiles, session,
            members.members)
        val composer = DiscussionComposerStore(userRepository(), GifRepository(gifs), scope,
            signedInGifFavorites())
        val live = MessagingLiveRepository(unusedApi(), connection, Json, scope)

        val services = ConversationServices(directory, ConversationRepository(conversations), outbox)

        return ConversationViewModel(services, live, composer, saved)
            .also { it.onAction(ConversationAction.Refresh) }
    }
}
