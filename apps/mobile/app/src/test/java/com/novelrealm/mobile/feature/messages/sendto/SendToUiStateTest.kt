package com.novelrealm.mobile.feature.messages.sendto

import com.novelrealm.client.model.ConversationStatus
import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.MessageKind
import com.novelrealm.client.model.MessagingReach
import com.novelrealm.mobile.core.data.messageoutbox.FakeMessageServer
import com.novelrealm.mobile.core.data.messageoutbox.MessageOutboxFixture
import com.novelrealm.mobile.core.data.messages.ConversationServices
import com.novelrealm.mobile.core.data.messages.MessagePagingFixture
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.ui.sendto.Recipient
import com.novelrealm.mobile.core.data.sendto.SendItem
import com.novelrealm.mobile.core.data.sendto.SendStart
import com.novelrealm.mobile.testing.MainDispatcherRule
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SendToUiStateTest {
    @get:Rule val mainDispatcherRule = MainDispatcherRule()
    @get:Rule val folder = TemporaryFolder()

    private val item = SendItem.Share(CardPassage("A passage", 5, "Dracula", null, 3, "The castle").messageShare(17))
    private val pages = MessagePagingFixture()
    private val server = FakeMessageServer()
    private val model by lazy {
        val outbox = MessageOutboxFixture(CoroutineScope(Dispatchers.Main), folder.root, server).outbox()

        SendToViewModel(ConversationServices(pages.directory, pages.conversations, outbox))
    }

    private val state get() = model.uiState.value

    @Test
    fun theFirstFourFacesAreTheFirstRowsOfTheGridWithoutDuplicates() {
        val people = (1L..5L).map { Recipient(it, "Member $it", null) }
        val recent = people.last().copy(conversationId = 13)
        val grid = SendToUiState(recents = listOf(recent), people = people)

        assertEquals(listOf(recent) + people.take(3), grid.faces())
        assertEquals(grid.rows().take(4), grid.faces())
    }

    @Test
    fun aFaceStartsTheSameGridWithoutASecondLoadAndRotationKeepsChanges() {
        model.onAction(SendToAction.Open(item, SendStart.Destinations()))

        val person = state.faces().single()
        val calls = pages.cursors.toList()
        val open = SendToAction.Open(item, SendStart.Pick(person))

        model.onAction(open)

        assertEquals(listOf(person), state.picked)
        assertEquals(calls, pages.cursors)

        model.onAction(SendToAction.Toggle(person))
        model.onAction(open)

        assertTrue(state.picked.isEmpty())
        assertFalse(state.canSend)
    }

    @Test
    fun aRequestThatBecamePendingCannotBePickedFromAnOlderFace() {
        val person = Recipient(3, "Kaito", null)
        val grid = SendToUiState(recents = listOf(person.copy(reach = MessagingReach.PENDING)))

        assertTrue(grid.started(SendStart.Pick(person)).picked.isEmpty())
    }

    @Test
    fun noNetworkLeavesSearchAvailableWithNobodyPicked() {
        pages.beforeFirst = { throw IOException("offline") }
        model.onAction(SendToAction.Open(item, SendStart.Destinations()))

        assertTrue(state.faces().isEmpty())

        model.onAction(SendToAction.Open(item, SendStart.Search))

        assertEquals(SendStart.Search, state.start)
        assertTrue(state.picked.isEmpty())
    }

    @Test
    fun aSlowReplyClosesAConversationBeforeTheSenderConfirmsTheChoice() {
        val reply = CompletableDeferred<Unit>()
        val person = Recipient(4, "Kaito", null, conversationId = 8)
        pages.beforeFirst = { reply.await() }
        pages.chats = listOf(DirectConversationResponse(archived = false, closed = true, id = 8, lastMessage = null,
            member = DirectMemberResponse(avatarUrl = null, id = 4, pseudo = "Kaito"), muted = false, pinned = false,
            status = ConversationStatus.ACTIVE, unreadCount = 0))

        model.onAction(SendToAction.Open(item, SendStart.Pick(person)))
        assertTrue(state.canSend)

        reply.complete(Unit)
        model.onAction(SendToAction.Toggle(person))
        model.onAction(SendToAction.Send)

        assertFalse(state.canSend)
        assertTrue(state.rows().none { it.id == person.id })
        assertTrue(server.received.isEmpty())
    }

    @Test
    fun restoringTheFormKeepsTheLatestChoiceAndNoteInsteadOfTheFirstFace() {
        val person = Recipient(4, "Kaito", null, conversationId = 8)
        val start = SendStart.Pick(person)
        model.onAction(SendToAction.Open(item, start))
        model.onAction(SendToAction.Toggle(person))
        model.onAction(SendToAction.Note("Chapter 3"))
        model.onAction(SendToAction.ToggleSpoiler)

        val draft = state.unsentDraft()

        model.onAction(SendToAction.Close)
        model.onAction(SendToAction.Open(item, start, draft))

        assertTrue(state.picked.isEmpty())
        assertEquals("Chapter 3", state.note)
        assertTrue(state.spoiler)
    }

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun aFriendIsFoundFromTheFirstLetterBeforeTheServerAnswers() = runTest {
        val friends = listOf("Kaito", "Margaux").mapIndexed { index, name -> Recipient(index + 10L, name, null) }

        assertEquals(friends.take(1), SendToUiState(recents = friends).searching("KA").rows())

        model.onAction(SendToAction.Open(item))
        model.onAction(SendToAction.Search("Ken"))
        advanceUntilIdle()

        assertEquals("Kenji", state.rows().single().pseudo)
        assertTrue(state.picked.isEmpty())
    }

    @Test
    fun theChosenConversationReceivesTheQuoteOnce() {
        val person = Recipient(3, "Kaito", null, conversationId = 8)

        model.onAction(SendToAction.Open(item, SendStart.Pick(person)))
        model.onAction(SendToAction.Send)
        model.onAction(SendToAction.Send)

        assertEquals(MessageKind.QUOTE, server.received.single().kind)
        assertEquals(17L, server.received.single().objectId)
        assertEquals(8L, state.receipts.single().conversationId)
        assertTrue(requireNotNull(state.unsentDraft()).picked.isEmpty())
    }
}
