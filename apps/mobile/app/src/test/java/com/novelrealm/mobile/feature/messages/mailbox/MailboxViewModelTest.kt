package com.novelrealm.mobile.feature.messages.mailbox

import androidx.lifecycle.SavedStateHandle
import com.novelrealm.client.api.MessagingStreamApi
import com.novelrealm.client.model.ConversationStatus
import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.UnreadResponse
import com.novelrealm.mobile.core.data.messages.Mailbox
import com.novelrealm.mobile.core.data.messages.MessagePagingFixture
import com.novelrealm.mobile.core.data.messages.MessagingLiveRepository
import com.novelrealm.mobile.core.ui.paging.NextPage
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.unusedApi
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class MailboxViewModelTest {
    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    private val chat = DirectConversationResponse(archived = false, id = 1, lastMessage = null,
        member = DirectMemberResponse(avatarUrl = null, id = 2, pseudo = "Reader"), muted = false, pinned = false,
        status = ConversationStatus.ACTIVE, unreadCount = 0)

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun retryingAFailedMailboxPageDoesNotReadTheFirstPageAgain() = runTest {
        val pages = MessagePagingFixture()
        pages.chats = listOf(chat, chat.copy(id = 9))

        val api = object : MessagingStreamApi by unusedApi<MessagingStreamApi>() {
            override suspend fun unread() = UnreadResponse(0, 0, 0, 0, 0)
        }

        val live = MessagingLiveRepository(api, emptyFlow(), Json, backgroundScope)
        val model = MailboxViewModel(pages.conversations, live, pages.messages, pages.directory, SavedStateHandle())
        model.onAction(MailboxAction.Retry)
        runCurrent()
        model.onAction(MailboxAction.More)

        val failed = model.uiState.value
        assertEquals(listOf(chat), failed.rows)
        assertNull(failed.error)
        assertTrue(failed.nextPage.canStart(retry = true))

        pages.beforeAppend = {}
        model.onAction(MailboxAction.More)
        assertEquals(listOf(null, "second"), pages.cursors)

        model.onAction(MailboxAction.RetryMore)
        assertEquals(listOf(null, "second", "second"), pages.cursors)
        assertEquals(pages.chats, model.uiState.value.rows)
        assertFalse(model.uiState.value.nextPage.showFooter)
    }

    @Test
    fun aPageInFlightKeepsAConversationMarkedReadAndDoesNotRestoreAnAcceptedRequest() {
        val unread = chat.copy(unreadCount = 1)
        val accepted = chat.copy(id = 9)
        val older = chat.copy(id = 10)
        val state = MailboxUiState(Mailbox.Requests, rows = listOf(unread, accepted), nextPage = NextPage("second"),
            loading = false).started(more = true)

        val changed = state.accepted(accepted.id).markedRead(chat.id)
        val loaded = changed.loaded(true, listOf(unread, accepted, older), null)

        assertEquals(listOf(chat, older), loaded.rows)
        assertNull(loaded.nextPage.cursor)
    }

    @Test
    fun aBlockClosesTheConfirmationAndRemovesOnlyTheBlockedRequest() {
        val kept = chat.copy(id = 9)
        val state = MailboxUiState(Mailbox.Requests, rows = listOf(chat, kept),
            safety = RequestSafety(chat, blocking = true))

        val blocked = state.blocked(chat.id)

        assertEquals(null, blocked.safety)
        assertEquals(listOf(kept), blocked.rows)
    }

    @Test
    fun acceptingARequestRemovesOnlyThatRequestAndItsPendingAnswer() {
        val kept = chat.copy(id = 9)
        val state = MailboxUiState(Mailbox.Requests, rows = listOf(chat, kept), answering = setOf(chat.id, kept.id))

        val accepted = state.accepted(chat.id)

        assertEquals(listOf(kept), accepted.rows)
        assertEquals(setOf(kept.id), accepted.answering)
    }

    @Test
    fun pinAndMuteUpdateVisibleRowsSilentlyInBothDirections() {
        val state = MailboxUiState(Mailbox.Inbox, rows = listOf(chat))

        for (command in listOf(MailboxCommand.Mute, MailboxCommand.Pin)) {
            val updated = if (command == MailboxCommand.Pin) chat.copy(pinned = true) else chat.copy(muted = true)
            val changed = state.changed(updated, command)
            assertEquals(listOf(updated), changed.rows)
            assertEquals(state, changed.changed(chat, command))
        }
    }

    @Test
    fun archiveAndUnarchiveRemoveTheConversationFromItsCurrentFolder() {
        for (folder in listOf(Mailbox.Inbox, Mailbox.Archived)) {
            val archived = folder == Mailbox.Archived
            val state = MailboxUiState(folder, rows = listOf(chat.copy(archived = archived)))
            val changed = state.changed(chat.copy(archived = !archived), MailboxCommand.Archive)
            assertEquals(emptyList<DirectConversationResponse>(), changed.rows)
        }
    }
}
