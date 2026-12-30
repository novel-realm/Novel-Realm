package com.novelrealm.mobile.feature.messages.sendto

import com.novelrealm.client.model.ConversationStatus
import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.MessageKind
import com.novelrealm.client.model.MessageShareResponse
import com.novelrealm.mobile.core.data.anchor.refusal
import com.novelrealm.mobile.core.data.messageoutbox.AUTHOR
import com.novelrealm.mobile.core.data.messageoutbox.FakeMessageServer
import com.novelrealm.mobile.core.data.messageoutbox.MessageDraft
import com.novelrealm.mobile.core.data.messageoutbox.MessageOutboxRepository
import com.novelrealm.mobile.core.data.messageoutbox.PendingMessage
import com.novelrealm.mobile.core.data.messageoutbox.of
import com.novelrealm.mobile.core.data.messageoutbox.outboxFixture
import com.novelrealm.mobile.core.data.messages.MessagePagingFixture
import com.novelrealm.mobile.core.data.messagework.deliverAll
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.sendto.Recipient
import com.novelrealm.mobile.feature.messages.conversation.ConversationUiState
import com.novelrealm.mobile.feature.messages.draft.ConversationOutbox
import com.novelrealm.mobile.feature.messages.thread.ConversationUpdates
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SendDeliveryRecoveryTest {
    @get:Rule val folder = TemporaryFolder()

    private val server = FakeMessageServer()
    private val paging = MessagePagingFixture()
    private val peer = DirectMemberResponse(avatarUrl = null, id = 2, pseudo = "Margaux")
    private val chat = DirectConversationResponse(archived = false, id = 8, lastMessage = null, member = peer,
        muted = false, pinned = false, status = ConversationStatus.DRAFT, unreadCount = 0)
    private val recipient = Recipient(peer.id, peer.pseudo, null, conversationId = chat.id)
    private val book = MessageShareResponse(null, null, null, null, null, 5, null, "Dracula", null, null, false, false)
    private val first = PendingMessage.from(MessageDraft("First", MessageKind.NOVEL, share = book))
    private val next = SendParcel(first.draft.copy(text = "Second"), AUTHOR)

    @Test
    fun openingTheConversationFromTheProfileShowsTheRefusedShareBesideTheDraft() = runTest {
        val outbox = afterRefusal()
        val draft = MessageDraft("Draft")
        outbox.change(chat.id) { it.copy(draft = draft) }

        var state = ConversationUiState(chat = chat)
        val updates = ConversationUpdates({ state }) { state = it(state) }
        val screen = ConversationOutbox(updates, outbox) {}
        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { screen.follow(chat) }

        assertEquals(listOf(first.clientId), state.pending.map { it.clientId })
        assertTrue(state.pending.single().failed)
        assertEquals(first.draft, state.pending.single().draft)
        assertEquals(draft, state.draft)
        assertEquals(setOf(chat.id), outbox.unsent.value.keys)
        assertTrue(server.received.isEmpty())
    }

    @Test
    fun aLaterShareUsesTheKnownConversationWithoutResendingTheRefusal() = runTest {
        val outbox = afterRefusal()
        val result = SendDelivery(outbox).deliver(recipient, next, Delivery())

        assertEquals(Delivery(chat.id), result)
        assertEquals(listOf("Second"), server.texts)
        assertEquals(setOf(chat.id), outbox.unsent.value.keys)

        val restored = outboxFixture(folder.root, server).outbox()
        val pending = restored.unsent.value.of(chat.id).pending.single()
        assertTrue(pending.failed)
        assertEquals(first.clientId, pending.clientId)
    }

    @Test
    fun learningTheConversationDuringAnOpeningKeepsTheOriginalOrderAndAnswersBothSheets() = runTest {
        val outbox = outboxFixture(folder.root, server).outbox(conversations = paging.conversations)
        val gate = CompletableDeferred<DirectConversationResponse>()
        paging.open = { gate.await() }
        server.open()

        val opening = async(start = CoroutineStart.UNDISPATCHED) { outbox.firstMessages.send(peer.id, first, AUTHOR) }
        val result = SendDelivery(outbox).deliver(recipient, next, Delivery())
        gate.complete(chat)

        assertEquals(ApiResult.Success(chat.id), opening.await())
        assertEquals(Delivery(chat.id), result)
        assertEquals(listOf("First", "Second"), server.texts)
        assertTrue(outbox.unsent.value.isEmpty())
    }

    @Test
    fun aConversationForAnotherMemberOrAccountCannotClaimTheRefusedShare() = runTest {
        val outbox = afterRefusal()
        outbox.firstMessages.attach(chat.copy(member = peer.copy(id = 3)), AUTHOR)
        outbox.firstMessages.attach(chat, AUTHOR + 1)

        assertEquals(setOf(-peer.id), outbox.unsent.value.keys)
        assertTrue(server.received.isEmpty())
    }

    @Test
    fun aConversationThatClosedWhileOpeningKeepsTheCardWithoutSendingIt() = runTest {
        val outbox = outboxFixture(folder.root, server).outbox(conversations = paging.conversations)
        paging.open = { awaitCancellation() }
        server.open()

        val opening = async(start = CoroutineStart.UNDISPATCHED) { outbox.firstMessages.send(peer.id, first, AUTHOR) }
        outbox.firstMessages.attach(chat.copy(closed = true), AUTHOR)

        assertEquals(ApiResult.Success(chat.id), opening.await())
        assertTrue(outbox.unsent.value.of(chat.id).refused)
        assertTrue(server.received.isEmpty())
    }

    private suspend fun TestScope.afterRefusal(): MessageOutboxRepository {
        val app = outboxFixture(folder.root, server)
        val initial = app.outbox(conversations = paging.conversations)
        paging.open = { awaitCancellation() }

        val opening = async(start = CoroutineStart.UNDISPATCHED) { initial.firstMessages.send(peer.id, first, AUTHOR) }

        initial.onSessionEnded()
        opening.await()
        paging.open = { throw refusal(HTTP_FORBIDDEN, "RECIPIENT_REFUSES_MESSAGES") }

        val restored = app.outbox(conversations = paging.conversations)
        assertTrue(restored.deliverAll(AUTHOR))
        assertTrue(restored.unsent.value.values.single().refused)
        server.open()

        return restored
    }
}
