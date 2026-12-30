package com.novelrealm.mobile.feature.messages.sendto

import com.novelrealm.client.model.ConversationStatus
import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.MessageKind
import com.novelrealm.client.model.MessageShareResponse
import com.novelrealm.client.model.MessagingReach
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.anchor.refusal
import com.novelrealm.mobile.core.data.messageoutbox.FakeMessageServer
import com.novelrealm.mobile.core.data.messageoutbox.AUTHOR
import com.novelrealm.mobile.core.data.messageoutbox.MessageDraft
import com.novelrealm.mobile.core.data.messageoutbox.MessageOutboxFixture
import com.novelrealm.mobile.core.data.messageoutbox.PendingMessage
import com.novelrealm.mobile.core.data.messageoutbox.of
import com.novelrealm.mobile.core.data.messageoutbox.stored
import com.novelrealm.mobile.core.data.messageoutbox.write
import com.novelrealm.mobile.core.data.messages.MessagePagingFixture
import com.novelrealm.mobile.core.data.messages.ConversationServices
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.sendto.Recipient
import com.novelrealm.mobile.core.data.sendto.SendItem
import com.novelrealm.mobile.testing.MainDispatcherRule
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val CHAT = 8L
private val Closed = UiText.Resource(R.string.messages_send_failed,
    listOf(UiText.Raw("Margaux"), UiText.Resource(R.string.messages_send_closed)))

/** The sheet and the conversation share one queue: what the sheet sends waits, fails and leaves like any message. */
class SendDeliveryTest {
    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    @get:Rule val folder = TemporaryFolder()

    private val book = SendItem.Share(
        MessageShareResponse(null, null, null, null, null, 5, null, "Le Nom du vent", null, null, false, false))
    private val other = SendItem.Share(book.card.copy(novelId = 6))
    private val margaux = Recipient(2, "Margaux", null, conversationId = CHAT, reach = MessagingReach.OPEN)
    private val server = FakeMessageServer()
    private val paging = MessagePagingFixture()
    private val opened = DirectConversationResponse(archived = false, id = CHAT, lastMessage = null,
        member = DirectMemberResponse(avatarUrl = null, id = margaux.id, pseudo = margaux.pseudo),
        muted = false, pinned = false,
        status = ConversationStatus.DRAFT, unreadCount = 0)

    private val app by lazy { MessageOutboxFixture(CoroutineScope(Dispatchers.Main), folder.root, server) }
    private val outbox by lazy { app.outbox(conversations = paging.conversations) }

    private val model by lazy {
        SendToViewModel(ConversationServices(paging.directory, paging.conversations, outbox))
    }

    private val state get() = model.uiState.value
    private val left get() = outbox.unsent.value.of(CHAT).pending

    @Test
    fun withoutANetworkTheSheetClosesAndItsMessagesLeaveBehindThoseAlreadyWaiting() {
        outbox.write("Avant", CHAT)
        outbox.change(CHAT) { it.copy(draft = MessageDraft("Un brouillon")) }

        send("Lisez-le")

        assertTrue(state.done)
        assertEquals(UiText.Resource(R.string.messages_send_receipt_waiting), state.receipts.single().message)

        server.received.clear()
        server.open()
        outbox.online()

        assertEquals(listOf("Avant", "Lisez-le"), server.texts)
        assertEquals("Un brouillon", outbox.unsent.value.of(CHAT).draft.text)
        assertEquals(emptyList<PendingMessage>(), left)
    }

    @Test
    fun aRefusalStaysInTheSheetAloneAndTheRetryCanStillSendIt() {
        server.answer = { throw refusal(HTTP_FORBIDDEN, "") }
        send("Lisez-le")

        assertFalse(state.done || state.sending)
        assertEquals(Closed, state.failureLine())
        assertEquals(emptyList<PendingMessage>(), left)

        server.received.clear()
        server.open()
        model.onAction(SendToAction.Send)

        assertTrue(state.done)
        assertEquals(listOf(MessageKind.NOVEL), server.received.map { it.kind })
    }

    @Test
    fun aMarkedNoteAndItsBookReachEachRecipientOnceEvenOnDoubleTap() {
        val gate = CompletableDeferred<Unit>()
        server.answer = { gate.await(); it.stored(1) }
        model.onAction(SendToAction.Open(book))
        model.onAction(SendToAction.Toggle(margaux))
        model.onAction(SendToAction.Toggle(Recipient(3, "Kenji", null, conversationId = 9)))
        model.onAction(SendToAction.Note("Last page"))
        model.onAction(SendToAction.ToggleSpoiler)

        model.onAction(SendToAction.Send)
        model.onAction(SendToAction.Send)
        gate.complete(Unit)

        assertTrue(state.done)
        assertEquals(2, server.received.size)
        assertEquals(2, server.received.distinctBy { it.clientId }.size)
        assertTrue(server.received.all { it.text == "Last page" && it.spoiler == true && it.objectId == 5L })
    }

    @Test
    fun aPersonLetGoAfterTheirRefusalNoLongerHoldsTheSheetOpen() {
        val kenji = Recipient(3, "Kenji", null, conversationId = 9, reach = MessagingReach.OPEN)
        server.answer = { throw refusal(HTTP_FORBIDDEN, "") }
        send()
        model.onAction(SendToAction.Toggle(margaux))
        model.onAction(SendToAction.Toggle(kenji))
        server.open()

        model.onAction(SendToAction.Send)

        assertTrue(state.done)
        assertEquals(UiText.Resource(R.string.messages_send_receipt_one), state.receipts.single().message)
    }

    @Test
    fun aRefusalAfterTheSheetClosedSaysSoAndKeepsTheMessageInTheConversation() {
        val gate = CompletableDeferred<Unit>()
        server.answer = { gate.await(); throw refusal(HTTP_FORBIDDEN, "") }
        send()
        model.onAction(SendToAction.Close)
        assertEquals(emptyList<SendReceipt>(), state.receipts)

        gate.complete(Unit)

        assertEquals(Closed, state.receipts.single().message)
        assertEquals(CHAT, state.receipts.single().conversationId)
        assertTrue(left.single().failed)
    }

    @Test
    fun aSecondSheetIsNeitherClosedNorMarkedByTheEndOfTheFirst() {
        val gate = CompletableDeferred<Unit>()
        server.answer = { gate.await(); it.stored(1) }
        send()
        model.onAction(SendToAction.Close)
        model.onAction(SendToAction.Open(other))
        model.onAction(SendToAction.Toggle(margaux))

        gate.complete(Unit)

        assertFalse(state.done || state.sending)
        assertEquals(other to listOf(margaux), state.item to state.picked)
        assertFalse(state.sent(margaux))
        assertEquals(UiText.Resource(R.string.messages_send_receipt_one), state.receipts.single().message)
    }

    @Test
    fun theFirstCardAndItsNoteSurviveARestartWhileTheConversationOpens() {
        val gate = CompletableDeferred<DirectConversationResponse>()
        val asked = mutableListOf<Long>()
        paging.open = { asked += it; gate.await() }
        send("First", margaux.copy(conversationId = null))

        assertEquals(listOf(margaux.id), asked)
        assertTrue(state.sending)

        val stored = app.store().load(AUTHOR).values.flatMap { it.pending }
        assertEquals(listOf("First"), stored.map { it.draft.text })

        app.account = null
        outbox.onSessionEnded()
        server.open()
        gate.complete(opened)
        assertTrue(server.received.isEmpty())

        app.account = AUTHOR

        val restarted = app.outbox(conversations = paging.conversations)
        restarted.online()

        assertEquals(listOf(margaux.id, margaux.id), asked)
        assertEquals(stored.single().clientId, server.received.single().clientId)
        assertEquals(5L, server.received.single().objectId)
        assertEquals(listOf("First"), server.texts)
        assertTrue(restarted.unsent.value.isEmpty())
    }

    @Test
    fun aPersonWithoutAConversationNeedsTheNetworkAndStaysInTheSheet() {
        model.onAction(SendToAction.Open(book))
        model.onAction(SendToAction.Toggle(margaux.copy(conversationId = null)))
        model.onAction(SendToAction.Send)

        assertFalse(state.done)
        assertEquals(listOf(margaux.id), state.failed.map { it.id })
        assertNull(state.deliveries.getValue(margaux.id).conversationId)
        assertEquals(emptyList<String?>(), server.texts)
        assertTrue(app.store().load(AUTHOR).isEmpty())

        paging.open = { opened }
        server.open()
        outbox.online()
        assertTrue(server.received.isEmpty())

        model.onAction(SendToAction.Send)

        assertEquals(5L, server.received.single().objectId)
        assertEquals(CHAT, state.receipts.single().conversationId)
    }

    @Test
    fun aRequestIncludesTheNoteAndLeavesTheConversationDraftAlone() {
        server.open()
        outbox.change(CHAT) { it.copy(draft = MessageDraft("Bonjour")) }

        send("Lisez-le", margaux.copy(reach = MessagingReach.REQUEST))

        assertTrue(state.done)
        assertEquals(listOf(MessageKind.NOVEL), server.received.map { it.kind })
        assertEquals("Lisez-le", server.received.single().text)
        assertEquals(MessageDraft("Bonjour"), outbox.unsent.value.of(CHAT).draft)
    }

    @Test
    fun aRefusedRequestKeepsTheNoteInTheSheetAndTheRetryWritesItOnce() {
        val stranger = margaux.copy(reach = MessagingReach.REQUEST)
        outbox.change(CHAT) { it.copy(draft = MessageDraft("Bonjour")) }
        server.answer = { throw refusal(HTTP_FORBIDDEN, "") }
        send("Lisez-le", stranger)

        assertEquals("Lisez-le" to Closed, state.note to state.failureLine())
        assertEquals(MessageDraft("Bonjour"), outbox.unsent.value.of(CHAT).draft)

        server.open()
        model.onAction(SendToAction.Note("Lisez-le vite"))
        model.onAction(SendToAction.Send)

        assertTrue(state.done)
        assertEquals("Lisez-le vite", server.received.last().text)
        assertEquals("Bonjour", outbox.unsent.value.of(CHAT).draft.text)
    }

    @Test
    fun aRequestRefusedAfterTheSheetClosedLeavesItsNoteInTheConversation() {
        val gate = CompletableDeferred<Unit>()
        server.answer = { gate.await(); throw refusal(HTTP_FORBIDDEN, "") }
        send("Lisez-le", margaux.copy(reach = MessagingReach.REQUEST))
        model.onAction(SendToAction.Close)

        gate.complete(Unit)

        assertTrue(left.single().failed)
        assertEquals("Lisez-le", left.single().draft.text)
        assertTrue(outbox.unsent.value.of(CHAT).draft.blank)
    }

    @Test
    fun aRotationKeepsThePickOfTheSheet() {
        model.onAction(SendToAction.Open(book))
        model.onAction(SendToAction.Toggle(margaux))
        model.onAction(SendToAction.Open(book))

        assertEquals(listOf(margaux), state.picked)
    }

    private fun send(note: String = "", person: Recipient = margaux) {
        model.onAction(SendToAction.Open(book))
        model.onAction(SendToAction.Toggle(person))
        model.onAction(SendToAction.Note(note))
        model.onAction(SendToAction.Send)
    }
}
