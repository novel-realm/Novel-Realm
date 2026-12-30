package com.novelrealm.mobile.feature.messages.thread

import com.novelrealm.client.api.DirectMessageApi
import com.novelrealm.client.api.MemberSafetyApi
import com.novelrealm.client.api.MemberSuggestionApi
import com.novelrealm.client.api.MessageReportApi
import com.novelrealm.client.model.ConversationStatus
import com.novelrealm.client.model.CursorPageResponseMemberSuggestionResponse
import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.DirectReactionRequest
import com.novelrealm.client.model.MemberSuggestionResponse
import com.novelrealm.client.model.ReactionResponse
import com.novelrealm.client.model.ReportReason
import com.novelrealm.client.model.SocialReportRequest
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.account.MemberApiFixture
import com.novelrealm.mobile.core.data.account.MemberRepository
import com.novelrealm.mobile.core.data.account.RelationshipRepository
import com.novelrealm.mobile.core.data.anchor.refusal
import com.novelrealm.mobile.core.data.messageoutbox.FakeMessageServer
import com.novelrealm.mobile.core.data.messageoutbox.MessageDraft
import com.novelrealm.mobile.core.data.messageoutbox.MessageOutboxFixture
import com.novelrealm.mobile.core.data.messageoutbox.MessageOutboxRepository
import com.novelrealm.mobile.core.data.messageoutbox.PendingMessage
import com.novelrealm.mobile.core.data.messageoutbox.of
import com.novelrealm.mobile.core.data.messages.MessageDirectoryRepository
import com.novelrealm.mobile.core.data.messages.MessageRepository
import com.novelrealm.mobile.core.data.readersearch.SuggestionDeck
import com.novelrealm.mobile.core.data.readersearch.SuggestionSource
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.data.session.TokenStore
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeResult
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.feature.messages.conversation.ConversationAction
import com.novelrealm.mobile.feature.messages.conversation.ConversationExit
import com.novelrealm.mobile.feature.messages.conversation.ConversationNotice
import com.novelrealm.mobile.feature.messages.conversation.ConversationUiState
import com.novelrealm.mobile.feature.messages.draft.ConversationOutbox
import com.novelrealm.mobile.feature.messages.info.ReportStep
import com.novelrealm.mobile.testing.InMemorySharedPreferences
import com.novelrealm.mobile.testing.InMemoryTokenVault
import com.novelrealm.mobile.testing.unusedApi
import java.io.IOException
import java.net.HttpURLConnection.HTTP_CONFLICT
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ConversationCommandsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val chat = DirectConversationResponse(archived = false, id = 1, lastMessage = null,
        member = DirectMemberResponse(avatarUrl = null, id = 2, pseudo = "Reader"), muted = false, pinned = false,
        status = ConversationStatus.ACTIVE, unreadCount = 0)
    private var state = ConversationUiState(chat = chat)
    private val forgotten = mutableListOf<Long>()

    @Test
    fun aConfirmedBlockExitsWithoutASuccessNotice() = runTest {
        val blocked = mutableListOf<Long>()
        val commands = commands(backgroundScope) { blocked.add(it) }

        commands.run(ConversationAction.Block)

        assertEquals(listOf(chat.member.id), blocked)
        assertEquals(listOf(chat.member.id), forgotten)
        assertEquals(ConversationExit.Blocked, state.exit)
        assertEquals(emptyList<ConversationNotice>(), state.notices)
        assertEquals(0, state.refusedBlocks)
        assertFalse(state.blocking)
    }

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun blockingInTheConversationAlsoFiltersSuggestionsAlreadyInFlight() = runTest {
        val answer = CompletableDeferred<CursorPageResponseMemberSuggestionResponse>()
        val suggestions = object : MemberSuggestionApi by unusedApi() {
            override suspend fun suggestions(cursor: String?, limit: Int?) = answer.await()
        }

        val relationships = relationships(suggestions) {}
        val deck = SuggestionDeck(SuggestionSource(2), relationships, backgroundScope)
        val reader = MemberApiFixture().reader
        val blocked = MemberSuggestionResponse(member = reader.copy(id = chat.member.id), reason = null)
        val other = MemberSuggestionResponse(member = reader, reason = null)
        runCurrent()

        commands(backgroundScope, relationships).run(ConversationAction.Block)
        runCurrent()
        answer.complete(CursorPageResponseMemberSuggestionResponse(listOf(blocked, other), null))
        runCurrent()

        assertTrue(deck.uiState.value.loaded)
        assertEquals(listOf(other), deck.uiState.value.rows)
    }

    @Test
    fun aFailedBlockKeepsTheConversationOpenAndShowsTheError() = runTest {
        val commands = commands(backgroundScope) { throw IOException("offline") }

        commands.run(ConversationAction.Block)

        assertNull(state.exit)
        assertEquals(emptyList<Long>(), forgotten)
        assertEquals(1, state.notices.size)
        assertEquals(1, state.refusedBlocks)
        assertFalse(state.blocking)
    }

    @Test
    fun aMessageOfAClosedConversationIsReportedAndAReportStillWaitingIsNotSaidSentAgain() = runTest {
        val reported = mutableListOf<Long>()
        val reasons = mutableListOf<ReportReason?>()
        val reports = object : MessageReportApi by unusedApi<MessageReportApi>() {
            override suspend fun reportMessage(id: Long, messageId: Long, socialReportRequest: SocialReportRequest) {
                if (messageId in reported) throw refusal(HTTP_CONFLICT, "ALREADY_REPORTED")

                reported += messageId
                reasons += socialReportRequest.reasonCode
            }
        }

        val commands = commands(backgroundScope, relationships(unusedApi()) {}, MessageRepository(unusedApi(), reports))
        state = state.copy(chat = chat.copy(closed = true))

        commands.run(ConversationAction.OpenReport(9))
        commands.run(ConversationAction.Report(ReportReason.HARASSMENT))

        assertEquals(ReportStep(messageId = 9, sent = true), state.reportStep)

        commands.run(ConversationAction.OpenReport(9))
        commands.run(ConversationAction.Report(ReportReason.OTHER))

        assertEquals(ReportStep(messageId = 9, failure = UiText.Resource(R.string.error_api_already_reported)),
            state.reportStep)
        assertEquals(listOf(9L), reported)
        assertEquals(listOf<ReportReason?>(ReportReason.HARASSMENT), reasons)
    }

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun aRemovalForEveryoneTheServerRefusesBringsTheMessageBackWithTheReason() = runTest {
        val api = object : DirectMessageApi by unusedApi<DirectMessageApi>() {
            override suspend fun unsend(id: Long, messageId: Long) {
                throw refusal(HTTP_FORBIDDEN, "RECIPIENT_REFUSES_MESSAGES")
            }
        }

        val commands = commands(backgroundScope, relationships(unusedApi()) {}, MessageRepository(api, unusedApi()))
        val mine = PendingMessage.from(MessageDraft("Sorry")).bubble(chat.id, 7).copy(id = 9)
        state = state.copy(messages = listOf(mine))

        commands.run(ConversationAction.Remove(mine.id, everyone = true))
        assertTrue(state.visibleMessages.single().removed)

        commands.run(ConversationAction.ResolveNotice(state.removals.single().notice.id, NrNoticeResult.Dismissed))
        runCurrent()

        assertEquals(listOf(mine), state.visibleMessages)
        assertEquals(1, state.notices.size)
    }

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun anUnsentMessageNoLongerLeavesWhileItsDeletionCanBeUndoneAndComesBackOnUndo() = runTest {
        val outbox = MessageOutboxFixture(backgroundScope, folder.root, FakeMessageServer()).outbox()
        val commands = commands(backgroundScope, relationships(unusedApi()) {}, outbox = outbox)
        val unsent = PendingMessage.from(MessageDraft("Sorry")).refused()
        outbox.change(chat.id) { it.with(listOf(unsent)) }

        commands.run(ConversationAction.Discard(unsent.clientId))
        assertEquals(emptyList<PendingMessage>(), outbox.unsent.value.of(chat.id).pending)

        commands.run(ConversationAction.ResolveNotice(state.removals.single().notice.id, NrNoticeResult.Performed))
        runCurrent()
        assertEquals(listOf(unsent), outbox.unsent.value.of(chat.id).pending)

        commands.run(ConversationAction.Discard(unsent.clientId))
        commands.run(ConversationAction.ResolveNotice(state.removals.single().notice.id, NrNoticeResult.Dismissed))
        runCurrent()
        assertEquals(emptyList<PendingMessage>(), outbox.unsent.value.of(chat.id).pending)
        assertTrue(state.removals.isEmpty())
    }

    @Test
    fun aReactionTheServerNeverGotGivesTheMessageBackTheOneItHad() = runTest {
        val api = ReactionAnswers()
        val commands = reactable(backgroundScope, api, mine("heart"))

        place(commands, "fire")
        assertEquals(mine("fire"), shown())

        api.answer("fire", accepted = false)

        assertEquals(mine("heart"), shown())
        assertEquals(1, state.notices.size)
    }

    @Test
    fun twoReactionsTheServerNeverGotLeaveTheMessageAsItWas() = runTest {
        val api = ReactionAnswers()
        val commands = reactable(backgroundScope, api, emptyList())

        place(commands, "heart")
        place(commands, "fire")
        api.answer("heart", accepted = false)
        api.answer("fire", accepted = false)

        assertEquals(emptyList<ReactionResponse>(), shown())
    }

    @Test
    fun aRefusedReactionGivesTheMessageBackTheLastOneTheServerAccepted() = runTest {
        val api = ReactionAnswers()
        val commands = reactable(backgroundScope, api, emptyList())

        place(commands, "heart")
        place(commands, "fire")
        api.answer("heart", accepted = true)
        assertEquals(mine("fire"), shown())

        api.answer("fire", accepted = false)

        assertEquals(mine("heart"), shown())
    }

    @Test
    fun theServerGetsTheReactionPlacedLastAfterItAnsweredTheFirst() = runTest {
        val api = ReactionAnswers()
        val commands = reactable(backgroundScope, api, emptyList())

        listOf("heart", "fire", "clap", "fire").forEach { place(commands, it) }
        assertEquals(listOf("heart"), api.asked)

        api.answer("heart", accepted = true)
        api.answer("fire", accepted = true)

        assertEquals(listOf("heart", "fire"), api.asked)
        assertEquals(mine("fire"), shown())
    }

    @Test
    fun aReactionStillReachesTheServerOnceTheConversationIsLeft() = runTest {
        val api = ReactionAnswers()
        val commands = reactable(backgroundScope, api, emptyList())
        val reactions = listOf("heart", "fire").map { place(commands, it) }

        reactions.forEach { it.cancel() }
        assertEquals(listOf("heart"), api.asked)
        api.answer("heart", accepted = true)
        api.answer("fire", accepted = true)

        assertEquals(listOf("heart", "fire"), api.asked)
    }

    @Test
    fun tappingTheSameHeartAgainWaitsForItBeforeRemovingIt() = runTest {
        val api = ReactionAnswers()
        val commands = reactable(backgroundScope, api, emptyList())

        repeat(2) { place(commands, "heart") }

        assertTrue(shown().isEmpty())
        assertEquals(listOf("heart"), api.asked)
        api.answer("heart", accepted = true)

        assertEquals(listOf("heart", null), api.asked)
        assertTrue(shown().isEmpty())
    }

    @Test
    fun aQueuedReactionNeverLeavesUnderAnotherAccount() = runTest {
        val api = ReactionAnswers()
        val app = MessageOutboxFixture(backgroundScope, folder.root, api)
        val outbox = app.outbox()
        val commands = reactable(backgroundScope, api, emptyList(), outbox)
        place(commands, "heart")
        place(commands, "fire")

        app.account = 2
        outbox.onSessionEnded()
        outbox.online()
        api.answer("heart", accepted = true)

        assertEquals(listOf("heart"), api.asked)
    }

    @Test
    fun aRefusedReactionLeavesWhatAPageReadMeanwhileBrought() = runTest {
        val api = ReactionAnswers()
        val commands = reactable(backgroundScope, api, emptyList())
        val peer = ReactionResponse("clap", chat.member.id)

        place(commands, "heart")
        state = state.copy(messages = state.messages.map { it.copy(reactions = listOf(peer) + mine("heart")) })
        api.answer("heart", accepted = false)

        assertEquals(listOf(peer), shown())
    }

    /** A server whose answer to each emoji the test gives when it wants. */
    private class ReactionAnswers : DirectMessageApi by unusedApi<DirectMessageApi>() {
        private val answers = mutableMapOf<String, CompletableDeferred<Unit>>()
        val asked = mutableListOf<String?>()

        override suspend fun unreact(id: Long, messageId: Long) {
            asked += null
        }

        override suspend fun react(id: Long, messageId: Long, directReactionRequest: DirectReactionRequest) {
            asked += directReactionRequest.emoji
            answers.getOrPut(directReactionRequest.emoji) { CompletableDeferred() }.await()
        }

        fun answer(emoji: String, accepted: Boolean) {
            val answer = answers.getValue(emoji)

            if (accepted) answer.complete(Unit) else answer.completeExceptionally(IOException("offline"))
        }
    }

    private fun mine(emoji: String) = listOf(ReactionResponse(emoji, 7))

    private fun shown() = state.messages.single().reactions

    /** The commands of a conversation signed in as member 7, with one message received that carries [reactions]. */
    private fun reactable(scope: CoroutineScope, api: DirectMessageApi, reactions: List<ReactionResponse>,
        outbox: MessageOutboxRepository = MessageOutboxFixture(scope, folder.root, api).outbox()):
        ConversationCommands {
        val received = PendingMessage.from(MessageDraft("Hello")).bubble(chat.id, chat.member.id)
            .copy(id = 9, reactions = reactions)
        state = ConversationUiState(chat = chat, messages = listOf(received),
            author = chat.member.copy(id = 7, pseudo = "Me"))

        return commands(scope, relationships(unusedApi()) {}, MessageRepository(api, unusedApi()), outbox)
    }

    /** Taps [emoji] on the message as it shows, and lets the request leave. */
    private fun TestScope.place(commands: ConversationCommands, emoji: String) =
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            commands.run(ConversationAction.React(state.messages.single(), emoji))
        }

    private fun commands(scope: CoroutineScope, onBlock: (Long) -> Unit) =
        commands(scope, relationships(unusedApi(), onBlock))

    private fun relationships(suggestions: MemberSuggestionApi, onBlock: (Long) -> Unit): RelationshipRepository {
        val safety = object : MemberSafetyApi by unusedApi<MemberSafetyApi>() {
            override suspend fun block(memberId: Long) = onBlock(memberId)
        }

        return RelationshipRepository(unusedApi(), safety, suggestions) { forgotten += it }
    }

    private fun commands(scope: CoroutineScope, relationships: RelationshipRepository,
        messages: MessageRepository = MessageRepository(unusedApi(), unusedApi()),
        outbox: MessageOutboxRepository = MessageOutboxFixture(scope, folder.root, FakeMessageServer()).outbox()):
        ConversationCommands {
        val session = SessionStore(TokenStore(InMemoryTokenVault()) { InMemorySharedPreferences() })
        val directory = MessageDirectoryRepository(unusedApi(), unusedApi(), relationships, unusedApi(), session,
            MemberRepository(unusedApi(), unusedApi()))
        val updates = ConversationUpdates({ state }, { state = it(state) })

        return ConversationCommands(updates, messages, directory, ConversationOutbox(updates, outbox) {}, scope)
    }
}
