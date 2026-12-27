package com.novelrealm.mobile.feature.messages.entry

import com.novelrealm.client.api.DirectConversationApi
import com.novelrealm.client.api.DirectConversationApi.FilterConversations
import com.novelrealm.client.api.MessagingStreamApi
import com.novelrealm.client.model.ConversationStatus
import com.novelrealm.client.model.CursorPageResponseDirectConversationResponse
import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.ReceiptRequest
import com.novelrealm.client.model.UnreadResponse
import com.novelrealm.mobile.core.data.account.MemberApiFixture
import com.novelrealm.mobile.core.data.account.MemberCommand
import com.novelrealm.mobile.core.data.anchor.refusal
import com.novelrealm.mobile.core.data.live.LiveSignal
import com.novelrealm.mobile.core.data.live.ServerSentEvent
import com.novelrealm.mobile.core.data.messageoutbox.FakeMessageServer
import com.novelrealm.mobile.core.data.messageoutbox.MessageDraft
import com.novelrealm.mobile.core.data.messageoutbox.PendingMessage
import com.novelrealm.mobile.core.data.messageoutbox.MessageOutboxFixture
import com.novelrealm.mobile.core.data.messageoutbox.UnsentMessages
import com.novelrealm.mobile.core.data.messageoutbox.of
import com.novelrealm.mobile.core.data.messageoutbox.write
import com.novelrealm.mobile.core.data.messages.ConversationRepository
import com.novelrealm.mobile.core.data.messages.MessagingLiveRepository
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeResult
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.unusedApi
import java.io.IOException
import java.net.HttpURLConnection.HTTP_BAD_REQUEST
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val CHAT = 8L
private const val OTHER_CHAT = 9L

class MessageSessionViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    @get:Rule val folder = TemporaryFolder()

    private val scope by lazy { CoroutineScope(main.dispatcher) }
    private val server = FakeMessageServer()
    private val app by lazy { MessageOutboxFixture(scope, folder.root, server) }
    private val outbox by lazy { app.outbox() }
    private var offline = false

    private val receipts = mutableListOf<Long>()
    private val folders = mutableListOf<FilterConversations?>()
    private val conversations = object : DirectConversationApi by unusedApi<DirectConversationApi>() {
        override suspend fun conversations(filter: FilterConversations?, q: String?, cursor: String?, limit: Int?):
            CursorPageResponseDirectConversationResponse {
            folders += filter

            return CursorPageResponseDirectConversationResponse(emptyList(), null)
        }

        override suspend fun conversation(id: Long) = DirectConversationResponse(archived = false, id = id,
            lastMessage = PendingMessage.from(MessageDraft("Encore")).bubble(id, 2).copy(id = 5, clientId = null),
            member = DirectMemberResponse(avatarUrl = null, id = 2, pseudo = "Margaux"), muted = false, pinned = false,
            status = ConversationStatus.ACTIVE, unreadCount = 5)

        override suspend fun delivered(id: Long, receiptRequest: ReceiptRequest) {
            receipts += receiptRequest.messageId
        }

        override suspend fun delete(id: Long) = answer()

        override suspend fun decline(id: Long) = answer()

        private fun answer() {
            if (offline) throw IOException("offline")
        }
    }

    private val session by lazy { sessionOf(live) }
    private val relationships = MemberApiFixture().relationships
    private var unread = CompletableDeferred(NO_UNREAD)
    private val stream = object : MessagingStreamApi by unusedApi<MessagingStreamApi>() {
        override suspend fun unread() = unread.await()
    }

    private val live by lazy { MessagingLiveRepository(stream, emptyFlow(), Json, scope) }

    private fun sessionOf(connection: Flow<LiveSignal>) =
        sessionOf(MessagingLiveRepository(stream, connection, Json, scope))

    private fun sessionOf(live: MessagingLiveRepository) =
        MessageSessionViewModel(live, ConversationRepository(conversations), outbox, relationships)

    @Test
    fun theMessagesWaitingLeaveWhenTheAppFindsTheNetwork() {
        write("Je lis Roman Beta")
        server.received.clear()
        server.open()

        session.onAction(MessageSessionAction.Network(available = true))

        assertEquals(listOf("Je lis Roman Beta"), server.texts)
        assertTrue(outbox.unsent.value.isEmpty())
    }

    @Test
    fun aConversationDeletedOrRefusedTakesItsUnsentMessagesWithIt() {
        for (refuse in listOf(false, true)) {
            write("Pour elle")
            write("Pour un autre", OTHER_CHAT)

            remove(refuse, NrNoticeResult.Dismissed)

            assertEquals(setOf(OTHER_CHAT), outbox.unsent.value.keys)
        }
    }

    @Test
    fun aRemovalUndoneOrRefusedByTheServerKeepsTheUnsentMessages() {
        write("Pour elle")

        remove(refuse = false, NrNoticeResult.Performed)
        offline = true
        remove(refuse = false, NrNoticeResult.Dismissed)

        assertEquals(setOf(CHAT), outbox.unsent.value.keys)
        assertEquals(1, session.uiState.value.notes.size)
    }

    @Test
    fun noMessageLeavesAConversationWhileItsRemovalCanBeUndone() {
        write("Pour elle")
        server.received.clear()
        server.open()

        session.onAction(MessageSessionAction.Remove(ConversationRemoval(CHAT, refuse = false)))
        session.onAction(MessageSessionAction.Network(available = true))
        assertEquals(emptyList<String>(), server.texts)

        session.onAction(MessageSessionAction.Resolve(session.uiState.value.removals.single().notice.id,
            NrNoticeResult.Performed))
        assertEquals(listOf("Pour elle"), server.texts)
    }

    @Test
    fun theUnsentMessagesSurviveAnAppThatDiesBeforeTheRemovalIsSettled() {
        write("Pour elle")
        outbox.change(CHAT) { it.copy(draft = MessageDraft("Un brouillon")) }
        server.received.clear()
        server.open()

        session.onAction(MessageSessionAction.Remove(ConversationRemoval(CHAT, refuse = false)))

        val restarted = app.outbox()
        restarted.online()

        assertEquals(listOf("Pour elle"), server.texts)
        assertEquals("Un brouillon", restarted.unsent.value.of(CHAT).draft.text)
    }

    @Test
    fun aMessageWrittenWhileTheRemovalWaitsLeavesOnceTheOldOnesAreGone() {
        write("Avant")
        server.received.clear()
        server.open()

        session.onAction(MessageSessionAction.Remove(ConversationRemoval(CHAT, refuse = false)))
        write("Finalement")
        assertEquals(emptyList<String>(), server.texts)

        session.onAction(MessageSessionAction.Resolve(session.uiState.value.removals.single().notice.id,
            NrNoticeResult.Dismissed))
        assertEquals(listOf("Finalement"), server.texts)
        assertTrue(outbox.unsent.value.isEmpty())
    }

    @Test
    fun theListLearnsWhichConversationsKeepARefusedMessage() {
        server.answer = { throw if (it.text == "Refusé") refusal(HTTP_BAD_REQUEST, "") else IOException("offline") }
        write("Refusé")
        write("En attente", OTHER_CHAT)
        assertEquals(setOf(CHAT), session.uiState.value.refused)

        outbox.change(CHAT) { UnsentMessages() }
        assertEquals(emptySet<Long>(), session.uiState.value.refused)
    }

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun aPhoneBackOnlineGetsMissedCountsWithoutWaitingForTheNextRetry() = runTest(main.dispatcher) {
        offline = true

        val model = sessionOf(flow {
            if (offline) throw IOException("offline")
            emit(LiveSignal.Opened)
            awaitCancellation()
        })

        model.onAction(MessageSessionAction.Start)
        model.onAction(MessageSessionAction.Network(available = false))
        advanceTimeBy(20.seconds)

        unread = CompletableDeferred(NO_UNREAD.copy(unreadConversationCount = 1, unreadCount = 1))
        offline = false
        model.onAction(MessageSessionAction.Network(available = true))
        advanceTimeBy(1.seconds)
        model.onAction(MessageSessionAction.Stop)

        assertEquals(1L, model.uiState.value.unread.unreadConversationCount)
    }

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun aReconnectionLooksForUndeliveredMessagesWithoutReadingTheWholeInbox() = runTest(main.dispatcher) {
        val connection = flow {
            emit(LiveSignal.Opened)
            awaitCancellation()
        }

        unread = CompletableDeferred(UnreadResponse(0, 0, 0, 1, 1))

        val model = sessionOf(connection)

        model.onAction(MessageSessionAction.Start)
        advanceTimeBy(1.seconds)
        model.onAction(MessageSessionAction.Stop)

        assertEquals(listOf(FilterConversations.UNREAD, FilterConversations.REQUESTS, FilterConversations.ARCHIVED),
            folders)
    }

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun aBlockRefreshesTheCountWithoutLookingForMissedDeliveriesInEveryFolder() = runTest(main.dispatcher) {
        val connection = flow {
            emit(LiveSignal.Opened)
            delay(1.seconds)
            emit(LiveSignal.Received(ServerSentEvent("messaging",
                """{"conversationId":null,"expiresAt":null,"kind":"REFRESH","messageId":null,"typing":null}""")))
            awaitCancellation()
        }

        val model = sessionOf(connection)
        unread = CompletableDeferred(UnreadResponse(0, 0, 0, 2, 2))
        model.onAction(MessageSessionAction.Start)
        advanceTimeBy(1.seconds)
        assertTrue(folders.isNotEmpty())
        folders.clear()

        unread = CompletableDeferred(UnreadResponse(0, 0, 0, 1, 1))
        advanceTimeBy(1.seconds)
        model.onAction(MessageSessionAction.Stop)

        assertEquals(1L, model.uiState.value.unread.unreadConversationCount)
        assertEquals(emptyList<FilterConversations>(), folders)
    }

    @Test
    fun theConversationOfAMemberJustBlockedNoLongerCounts() = runTest {
        unread = CompletableDeferred(UnreadResponse(0, 0, 0, 2, 3))
        session.onAction(MessageSessionAction.Start)

        val before = session.uiState.value.unread

        unread = CompletableDeferred(UnreadResponse(0, 0, 0, 1, 1))
        relationships.change(CHAT, MemberCommand.Block)
        session.onAction(MessageSessionAction.Stop)

        assertEquals(2L, before.unreadConversationCount)
        assertEquals(1L, session.uiState.value.unread.unreadConversationCount)
    }

    @Test
    fun theCountsAskedBeforeABlockDoNotReachTheEnvelopeAfterIt() = runTest {
        val asked = CompletableDeferred<UnreadResponse>()

        unread = asked
        session.onAction(MessageSessionAction.Start)
        unread = CompletableDeferred(UnreadResponse(0, 0, 0, 1, 1))
        relationships.change(CHAT, MemberCommand.Block)
        asked.complete(UnreadResponse(0, 0, 0, 2, 3))
        session.onAction(MessageSessionAction.Stop)

        assertEquals(1L, live.unreadConversations.value)
    }

    @Test
    fun theCountsAskedBeforeADeletionDoNotReachTheEnvelopeAfterIt() = runTest {
        val asked = CompletableDeferred<UnreadResponse>()

        unread = asked
        session.onAction(MessageSessionAction.Start)
        unread = CompletableDeferred(UnreadResponse(0, 0, 0, 1, 1))
        remove(refuse = false, NrNoticeResult.Dismissed)
        asked.complete(UnreadResponse(0, 0, 0, 2, 3))
        session.onAction(MessageSessionAction.Stop)

        assertEquals(1L, live.unreadConversations.value)
    }

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun severalMessagesInARowAskForOneReceipt() = runTest(main.dispatcher) {
        val connection = flow {
            for (id in 1L..5L) emit(LiveSignal.Received(ServerSentEvent("messaging",
                """{"conversationId":$CHAT,"expiresAt":null,"kind":"MESSAGE","messageId":$id,"typing":null}""")))

            awaitCancellation()
        }

        val model = sessionOf(connection)

        model.onAction(MessageSessionAction.Start)
        advanceTimeBy(1.seconds)
        model.onAction(MessageSessionAction.Stop)

        assertEquals(listOf(5L), receipts)
    }

    private fun write(text: String, chat: Long = CHAT) = outbox.write(text, chat)

    private fun remove(refuse: Boolean, result: NrNoticeResult) {
        session.onAction(MessageSessionAction.Remove(ConversationRemoval(CHAT, refuse)))
        session.onAction(MessageSessionAction.Resolve(session.uiState.value.removals.single().notice.id, result))
    }
}
