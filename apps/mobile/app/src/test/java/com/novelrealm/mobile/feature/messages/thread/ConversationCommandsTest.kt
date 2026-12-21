package com.novelrealm.mobile.feature.messages.thread

import com.novelrealm.client.api.DirectMessageApi
import com.novelrealm.client.api.MemberSafetyApi
import com.novelrealm.client.api.MemberSuggestionApi
import com.novelrealm.client.api.MessageReportApi
import com.novelrealm.client.model.ConversationStatus
import com.novelrealm.client.model.CursorPageResponseMemberSuggestionResponse
import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.DirectReportRequest
import com.novelrealm.client.model.MemberSuggestionResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.account.MemberApiFixture
import com.novelrealm.mobile.core.data.account.MemberRepository
import com.novelrealm.mobile.core.data.account.RelationshipRepository
import com.novelrealm.mobile.core.data.anchor.refusal
import com.novelrealm.mobile.core.data.messages.MessageDirectoryRepository
import com.novelrealm.mobile.core.data.messages.MessageRepository
import com.novelrealm.mobile.core.data.readersearch.SuggestionDeck
import com.novelrealm.mobile.core.data.readersearch.SuggestionSource
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.data.session.TokenStore
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.feature.messages.conversation.ConversationAction
import com.novelrealm.mobile.feature.messages.conversation.ConversationExit
import com.novelrealm.mobile.feature.messages.conversation.ConversationNotice
import com.novelrealm.mobile.feature.messages.conversation.ConversationUiState
import com.novelrealm.mobile.feature.messages.draft.MessageDraft
import com.novelrealm.mobile.feature.messages.draft.PendingMessage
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
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationCommandsTest {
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
        assertFalse(state.blocking)
    }

    @Test
    fun aMessageOfAClosedConversationIsReportedAndAReportStillWaitingIsNotSaidSentAgain() = runTest {
        val reported = mutableListOf<Long>()
        val reports = object : MessageReportApi by unusedApi<MessageReportApi>() {
            override suspend fun reportMessage(id: Long, messageId: Long, directReportRequest: DirectReportRequest) {
                if (messageId in reported) throw refusal(HTTP_CONFLICT, "ALREADY_REPORTED")

                reported += messageId
            }
        }

        val commands = commands(backgroundScope, relationships(unusedApi()) {}, MessageRepository(unusedApi(), reports))
        state = state.copy(chat = chat.copy(closed = true))

        commands.run(ConversationAction.OpenReport(9))
        commands.run(ConversationAction.Report("HARASSMENT"))

        assertEquals(ReportStep(messageId = 9, sent = true), state.reportStep)

        commands.run(ConversationAction.OpenReport(9))
        commands.run(ConversationAction.Report("OTHER"))

        assertEquals(ReportStep(messageId = 9, failure = UiText.Resource(R.string.error_api_already_reported)),
            state.reportStep)
        assertEquals(listOf(9L), reported)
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

        commands.commitAll()
        runCurrent()

        assertEquals(listOf(mine), state.visibleMessages)
        assertEquals(1, state.notices.size)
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
        messages: MessageRepository = MessageRepository(unusedApi(), unusedApi())): ConversationCommands {
        val session = SessionStore(TokenStore(InMemoryTokenVault()) { InMemorySharedPreferences() })
        val directory = MessageDirectoryRepository(unusedApi(), unusedApi(), relationships, unusedApi(), session,
            MemberRepository(unusedApi(), unusedApi()))
        val updates = ConversationUpdates({ state }, { state = it(state) })

        return ConversationCommands(updates, messages, directory, scope)
    }
}
