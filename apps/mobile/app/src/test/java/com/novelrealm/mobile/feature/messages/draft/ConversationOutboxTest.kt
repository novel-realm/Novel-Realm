package com.novelrealm.mobile.feature.messages.draft

import com.novelrealm.client.model.ConversationStatus
import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.DirectMentionResponse
import com.novelrealm.client.model.DirectMessageResponse
import com.novelrealm.client.model.MessageKind
import com.novelrealm.client.model.MessageShareResponse
import com.novelrealm.client.model.MessagingReach
import com.novelrealm.client.model.MessagingStreamResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.anchor.refusal
import com.novelrealm.mobile.core.data.messageoutbox.AUTHOR
import com.novelrealm.mobile.core.data.messageoutbox.FakeMessageServer
import com.novelrealm.mobile.core.data.messageoutbox.MESSAGE_LIMIT
import com.novelrealm.mobile.core.data.messageoutbox.MessageDraft
import com.novelrealm.mobile.core.data.messageoutbox.MessageOutboxFixture
import com.novelrealm.mobile.core.data.messageoutbox.PendingMessage
import com.novelrealm.mobile.core.data.messageoutbox.UnsentMessages
import com.novelrealm.mobile.core.data.messageoutbox.of
import com.novelrealm.mobile.core.data.messageoutbox.stored
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.feature.messages.conversation.ConversationAction
import com.novelrealm.mobile.feature.messages.conversation.ConversationNotice
import com.novelrealm.mobile.feature.messages.conversation.ConversationUiState
import com.novelrealm.mobile.feature.messages.thread.ConversationUpdates
import com.novelrealm.mobile.feature.messages.thread.changeTo
import java.net.HttpURLConnection.HTTP_BAD_REQUEST
import java.net.HttpURLConnection.HTTP_CONFLICT
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val WRITTEN_LONG_AGO = 86_400L
private const val MENTIONS = 5L

@OptIn(ExperimentalCoroutinesApi::class)
class ConversationOutboxTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val chat = DirectConversationResponse(archived = false, id = 8, lastMessage = null,
        member = DirectMemberResponse(avatarUrl = null, id = 2, pseudo = "Margaux"), muted = false, pinned = false,
        status = ConversationStatus.ACTIVE, unreadCount = 0)
    private val book =
        MessageShareResponse(null, null, null, null, null, 5, null, "Le Nom du vent", null, null, false, false)
    private val scope = CoroutineScope(UnconfinedTestDispatcher())
    private val server = FakeMessageServer()
    private val messages by lazy { MessageOutboxFixture(scope, folder.root, server).outbox() }
    private var state = ConversationUiState(chat = chat)
    private val refreshed = mutableListOf<Set<MessagingStreamResponse>>()
    private lateinit var outbox: ConversationOutbox

    @Before
    fun open() {
        outbox = opened()
    }

    @Test
    fun declinedTermsRestoreTheWholeDraftAndStopTheSecondSend() = runTest {
        declineTerms()
        write(MessageDraft("With a book", MessageKind.NOVEL, share = book))

        outbox.send()

        assertEquals(1, server.received.size)
        assertEquals(MessageDraft("With a book", MessageKind.NOVEL, share = book), state.draft)
        assertTrue(state.pending.isEmpty())
        assertFalse(state.closedToYou)
    }

    @Test
    fun declinedTermsOnReconnectRequireAnExplicitRetryForTheRestOfTheQueue() = runTest {
        write(MessageDraft("With a book", MessageKind.NOVEL, share = book))
        outbox.send()
        write(MessageDraft("Something else"))

        declineTerms()
        messages.online()
        messages.online()

        assertEquals(2, server.received.size)
        assertEquals(2, state.pending.size)
        assertTrue(state.pending.all { it.failed && !it.waiting })
        assertEquals("Something else", state.draft.text)
    }

    @Test
    fun aCardWithTextGoesAsTwoMessagesTheCardFirst() = runTest {
        server.open()
        write(MessageDraft("Lisez-le", MessageKind.NOVEL, share = book))

        outbox.send()

        assertEquals(listOf(MessageKind.NOVEL, MessageKind.TEXT), server.received.map { it.kind })
        assertEquals(listOf(null, "Lisez-le"), server.texts)
        assertEquals(server.received.map { it.clientId }, state.messages.map { it.clientId })
        assertEquals(MessageDraft(), state.draft)
        assertTrue(state.pending.isEmpty())
        assertEquals(listOf(changeTo(chat.id, 1), changeTo(chat.id, 2)), refreshed)
    }

    @Test
    fun aFirstRequestTakesTheCardAndItsTextWaitsInTheFieldUntilThePersonAccepts() = runTest {
        server.open()
        writeToAStranger(MessageDraft("Lisez-le", MessageKind.NOVEL, share = book))

        outbox.send()

        assertEquals(listOf(MessageKind.NOVEL), server.received.map { it.kind })
        assertEquals(MessageDraft("Lisez-le"), state.draft)
        assertEquals(UiText.Resource(R.string.messages_outbox_request_one_message), state.notices.single().message)

        outbox.send()
        assertEquals(1, server.received.size)

        state = ConversationUiState(chat = chat)
        opened().send()
        assertEquals(listOf(null, "Lisez-le"), server.texts)
        assertEquals(MessageDraft(), state.draft)
    }

    @Test
    fun aFirstRequestThatWaitsForTheNetworkHoldsWhatIsWrittenAfterIt() = runTest {
        writeToAStranger(MessageDraft("Bonjour"))
        outbox.send()
        assertEquals(emptyList<ConversationNotice>(), state.notices)

        outbox.compose(ConversationAction.Text("Encore un mot"))
        outbox.send()

        assertEquals(listOf("Bonjour"), state.pending.map { it.draft.text })
        assertEquals("Encore un mot", state.draft.text)
    }

    @Test
    fun aTextTheServerHoldsBehindARequestTheScreenDidNotKnowComesBackToTheField() = runTest {
        val member = DirectMentionResponse(null, false, 3, "Aragorn", handle = "Aragorn")

        server.answer = {
            if (server.received.size == 1) it.stored(1) else throw refusal(HTTP_CONFLICT, "REQUEST_NOT_ACCEPTED")
        }

        state = state.copy(chat = chat.copy(status = ConversationStatus.DRAFT))
        write(MessageDraft("Lisez-le @Aragorn", MessageKind.NOVEL, share = book, mentions = listOf(member)))

        outbox.send()

        assertEquals(MessageDraft("Lisez-le @Aragorn", mentions = listOf(member)), state.draft)
        assertTrue(state.pending.isEmpty())
        assertEquals(UiText.Resource(R.string.messages_outbox_request_one_message), state.notices.single().message)
    }

    @Test
    fun aRefusedCardOfAFirstRequestLeavesItsTextInTheFieldAndTheCardToSendAgain() = runTest {
        server.answer = { throw refusal(HTTP_BAD_REQUEST, "") }
        writeToAStranger(MessageDraft("Lisez-le", MessageKind.NOVEL, share = book))

        outbox.send()

        assertEquals(MessageKind.NOVEL to true, state.pending.single().let { it.draft.kind to it.failed })
        assertEquals("Lisez-le", state.draft.text)
    }

    @Test
    fun declinedTermsGiveTheCardOfAFirstRequestBackToItsText() = runTest {
        declineTerms()
        writeToAStranger(MessageDraft("Lisez-le", MessageKind.NOVEL, share = book))

        outbox.send()

        assertEquals(MessageDraft("Lisez-le", MessageKind.NOVEL, share = book), state.draft)
        assertTrue(state.pending.isEmpty())
    }

    @Test
    fun aWaitingMessageAndTheTextBeingTypedAreThereWhenTheConversationOpensAgain() = runTest {
        write(MessageDraft("Hors ligne"))
        outbox.send()
        outbox.compose(ConversationAction.Text("Un brouillon"))

        state = ConversationUiState(chat = chat)
        opened()

        assertEquals("Hors ligne" to true, state.pending.single().let { it.draft.text to it.waiting })
        assertEquals("Un brouillon", state.draft.text)
    }

    @Test
    fun anOfflineSendStopsRetryingWhenTheRecipientLeaves() = runTest {
        write(MessageDraft("Hello @Margaux", mentions = listOf(DirectMentionResponse(avatarUrl = null,
            handle = chat.member.pseudo, id = chat.member.id, pseudo = chat.member.pseudo))))
        outbox.send()

        val pending = state.pending.single()

        state = state.copy(chat = chat.copy(member = chat.member.copy(deleted = true)))
        outbox.reconcile()
        messages.online()
        outbox.retry(pending.clientId)

        assertFalse(state.canWrite)
        assertTrue(state.pending.single().failed)
        assertTrue(state.pending.single().draft.mentions.isEmpty())
        assertEquals("Hello @Margaux", state.pending.single().draft.text)
        assertEquals(1, server.received.size)
    }

    @Test
    fun aWaitingMessageIsKeptUnsentWithTheDraftsWhenTheRecipientClosesTheConversation() = runTest {
        write(MessageDraft("Hello"))
        outbox.send()

        val pending = state.pending.single()
        val edited = MessageDraft("Corrected", editingId = 4)
        val setAside = MessageDraft("Later")
        messages.change(chat.id) { it.copy(draft = edited, stash = setAside) }

        state = state.copy(chat = chat.copy(closed = true))
        outbox.reconcile()
        messages.online()
        outbox.retry(pending.clientId)

        assertFalse(state.canWrite)
        assertEquals(listOf(pending.refused()), state.pending)
        assertEquals(edited, state.draft)
        assertEquals(setAside, state.stash)
        assertEquals(1, server.received.size)
    }

    @Test
    fun aServerRefusalFailsTheMessageAndAForbiddenOneClosesTheField() = runTest {
        server.answer = { throw refusal(HTTP_BAD_REQUEST, "") }
        write(MessageDraft("Hello"))

        outbox.send()
        assertTrue(state.pending.single().failed)
        assertEquals(1, state.notices.size)
        assertEquals(listOf(emptySet<MessagingStreamResponse>()), refreshed)

        server.answer = { throw refusal(HTTP_FORBIDDEN, "RECIPIENT_REFUSES_MESSAGES") }
        outbox.retry(state.pending.single().clientId)
        assertTrue(state.closedToYou)
        assertFalse(state.canWrite)
    }

    @Test
    fun aRefusedMessageGoesBackToAnEmptyFieldOnly() = runTest {
        server.answer = { throw refusal(HTTP_BAD_REQUEST, "") }
        write(MessageDraft("Refused", reply = null))
        outbox.send()

        val refused = state.pending.single()

        outbox.compose(ConversationAction.Text("Being written"))
        outbox.rework(refused.clientId)
        assertEquals("Being written" to 1, state.draft.text to state.pending.size)

        outbox.compose(ConversationAction.Text(""))
        outbox.rework(refused.clientId)
        assertEquals(refused.draft, state.draft)
        assertTrue(state.pending.isEmpty())
        assertTrue(state.focusField)
    }

    @Test
    fun aWaitingMessageGoesBackToTheFieldAndLeavesOnlyOnceCorrected() = runTest {
        write(MessageDraft("Je lis Roman Alpha"))
        outbox.send()
        outbox.rework(state.pending.single().clientId)

        server.received.clear()
        server.open()
        messages.online()
        assertEquals("Je lis Roman Alpha" to 0, state.draft.text to server.received.size)

        outbox.compose(ConversationAction.Text("Je lis Roman Beta"))
        outbox.send()
        assertEquals(listOf("Je lis Roman Beta"), server.texts)
    }

    @Test
    fun aMessageTakenOutLeavesTheDeviceTooAndOneAlreadyLeavingStays() = runTest {
        write(MessageDraft("Waiting"))
        outbox.send()

        assertNotNull(outbox.takeOut(state.pending.single().clientId))
        assertTrue(state.pending.isEmpty())
        assertEquals(UnsentMessages(), messages.unsent.value.of(chat.id))

        server.answer = { awaitCancellation() }
        write(MessageDraft("Leaving"))
        outbox.send()

        assertNull(outbox.takeOut(state.pending.single().clientId))
        assertEquals("Leaving", state.pending.single().draft.text)
    }

    @Test
    fun aMessageTheServerAlreadyShowsIsNotShownTwiceNorSentAgain() = runTest {
        write(MessageDraft("Arrived"))
        outbox.send()

        val pending = state.pending.single()
        state = state.copy(messages = listOf(pending.bubble(chat.id, AUTHOR).copy(id = 5)))
        outbox.reconcile()
        messages.online()

        assertTrue(state.pending.isEmpty())
        assertEquals(1, server.received.size)
    }

    @Test
    fun anEditLeftOpenIsTakenUpAgainOnlyWhileTheServerStillAcceptsIt() = runTest {
        val recent = message(Instant.now())
        state = state.copy(messages = listOf(recent))
        outbox.compose(ConversationAction.Text("A draft"))
        outbox.compose(ConversationAction.Edit(recent))
        assertTrue(state.focusField)

        opened()
        assertEquals(recent.id, state.draft.editingId)

        state = state.copy(messages = listOf(message(Instant.now().minusSeconds(WRITTEN_LONG_AGO))))
        opened()
        assertNull(state.draft.editingId)
        assertEquals("A draft", state.draft.text)
        assertNull(state.stash)
    }

    @Test
    fun aTextPastTheLimitIsKeptWholeUntilItIsShortened() = runTest {
        val long = "a".repeat(MESSAGE_LIMIT + 1)

        outbox.compose(ConversationAction.Text(long))
        outbox.send()

        assertEquals(long, state.draft.text)
        assertTrue(state.pending.isEmpty())
    }

    @Test
    fun aSixthMemberIsNotMentionedAndTheReaderHearsItUntilANameLeavesTheText() = runTest {
        (1L..MENTIONS).forEach { mention(it) }
        assertTrue(state.notices.isEmpty())

        mention(MENTIONS + 1)
        assertEquals((1L..MENTIONS).toList(), state.draft.mentions.map { it.id })
        assertEquals(UiText.Plural(R.plurals.error_api_too_many_message_mentions, MENTIONS.toInt()),
            state.notices.single().message)

        outbox.compose(ConversationAction.Text(state.draft.text.replace("@Reader1 ", "")))
        mention(MENTIONS + 1)
        assertEquals((2L..MENTIONS + 1).toList(), state.draft.mentions.map { it.id })
    }

    private fun mention(id: Long) {
        val member = DirectMemberResponse(avatarUrl = null, id = id, pseudo = "Reader$id")

        outbox.compose(ConversationAction.Mention(member, state.draft.text + "@${member.pseudo} "))
    }

    private fun message(at: Instant): DirectMessageResponse =
        PendingMessage.from(MessageDraft("Sent"), at).bubble(chat.id, AUTHOR).copy(id = 4)

    /** The screen on the conversation: another call is the member coming back to it. */
    private fun opened(): ConversationOutbox {
        val updates = ConversationUpdates({ state }) { state = it(state) }
        val screen = ConversationOutbox(updates, messages) { refreshed += it }
        scope.launch { screen.follow(chat.id) }

        return screen
    }

    private fun write(draft: MessageDraft) = messages.change(chat.id) { it.copy(draft = draft) }

    private fun writeToAStranger(draft: MessageDraft) {
        state = state.copy(chat = chat.copy(status = ConversationStatus.DRAFT), reach = MessagingReach.REQUEST)
        write(draft)
    }

    private fun declineTerms() {
        server.answer = { throw refusal(HTTP_FORBIDDEN, "COMMUNITY_TERMS_REQUIRED") }
    }
}
