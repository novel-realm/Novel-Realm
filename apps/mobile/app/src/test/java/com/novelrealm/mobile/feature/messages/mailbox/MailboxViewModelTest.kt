package com.novelrealm.mobile.feature.messages.mailbox

import androidx.lifecycle.SavedStateHandle
import com.novelrealm.client.api.DirectConversationApi
import com.novelrealm.client.api.MessagingStreamApi
import com.novelrealm.client.model.ConversationStatus
import com.novelrealm.client.model.CursorPageResponseDirectConversationResponse
import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.PreferencesRequest
import com.novelrealm.client.model.UnreadResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.messagecache.MessagingCacheStore
import com.novelrealm.mobile.core.data.messageoutbox.FakeMessageServer
import com.novelrealm.mobile.core.data.messageoutbox.outboxFixture
import com.novelrealm.mobile.core.data.messages.ConversationRepository
import com.novelrealm.mobile.core.data.messages.Mailbox
import com.novelrealm.mobile.core.data.messages.MessagePagingFixture
import com.novelrealm.mobile.core.data.messages.MessagingLiveRepository
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.paging.NextPage
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.unusedApi
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MailboxViewModelTest {
    @get:Rule val mainDispatcherRule = MainDispatcherRule()
    @get:Rule val folder = TemporaryFolder()

    private val chat = DirectConversationResponse(archived = false, id = 1, lastMessage = null,
        member = DirectMemberResponse(avatarUrl = null, id = 2, pseudo = "Reader"), muted = false, pinned = false,
        status = ConversationStatus.ACTIVE, unreadCount = 0)

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun retryingAFailedMailboxPageDoesNotReadTheFirstPageAgain() = runTest {
        val pages = MessagePagingFixture()
        pages.chats = listOf(chat, chat.copy(id = 9))

        val model = MailboxViewModel(pages.conversations, live(), outbox(), pages.directory, SavedStateHandle())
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
    @OptIn(ExperimentalCoroutinesApi::class)
    fun aChangeTheServerNeverGotSaysSoOnceAndKeepsTheRowsWithoutAskingToReloadThem() = runTest {
        val pages = MessagePagingFixture()
        var reads = 0
        val api = object : DirectConversationApi by unusedApi<DirectConversationApi>() {
            override suspend fun conversations(filter: DirectConversationApi.FilterConversations?, q: String?,
                cursor: String?, limit: Int?): CursorPageResponseDirectConversationResponse {
                reads++

                return CursorPageResponseDirectConversationResponse(listOf(chat), null)
            }

            override suspend fun update(id: Long, preferencesRequest: PreferencesRequest) = throw IOException("offline")

            override suspend fun accept(id: Long) = throw IOException("offline")
        }

        val model = MailboxViewModel(ConversationRepository(api), live(), outbox(), pages.directory,
            SavedStateHandle())

        model.onAction(MailboxAction.Retry)
        runCurrent()
        model.onAction(MailboxAction.Change(chat, MailboxCommand.Archive))
        model.onAction(MailboxAction.Accept(chat))
        runCurrent()

        val refused = model.uiState.value
        assertEquals(List(2) { UiText.Resource(R.string.error_network_unreachable_message) },
            refused.notices.map { it.message })
        assertNull(refused.error)
        assertEquals(listOf(chat), refused.rows)
        assertEquals(emptySet<Long>(), refused.answering)

        refused.notices.forEach { model.onAction(MailboxAction.NoticeTaken(it.id)) }

        assertEquals(refused.copy(notices = emptyList()), model.uiState.value)
        assertEquals(1, reads)
    }

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun aConversationDeletedOrRefusedLeavesTheListWithoutTheLiveStream() = runTest {
        val pages = MessagePagingFixture()
        val others = listOf(chat, chat.copy(id = 9), chat.copy(id = 10))
        val api = object : DirectConversationApi by unusedApi<DirectConversationApi>() {
            override suspend fun conversations(filter: DirectConversationApi.FilterConversations?, q: String?,
                cursor: String?, limit: Int?) = CursorPageResponseDirectConversationResponse(others, null)

            override suspend fun delete(id: Long) = if (id == 10L) throw IOException("offline") else Unit

            override suspend fun decline(id: Long) = Unit
        }

        val conversations = ConversationRepository(api)
        val model = MailboxViewModel(conversations, live(), outbox(), pages.directory, SavedStateHandle())
        model.onAction(MailboxAction.Retry)
        runCurrent()

        conversations.delete(chat.id)
        conversations.decide(9, accept = false)
        conversations.delete(10)
        runCurrent()

        assertEquals(listOf(10L), model.uiState.value.rows.map { it.id })
    }

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun leavingASearchShowsTheInboxOfTheDeviceWhileTheServerIsSlow() = runTest {
        val pages = MessagePagingFixture()
        val found = chat.copy(id = 9)
        val slow = CompletableDeferred<Unit>()
        var answered = true
        val api = object : DirectConversationApi by unusedApi<DirectConversationApi>() {
            override suspend fun conversations(filter: DirectConversationApi.FilterConversations?, q: String?,
                cursor: String?, limit: Int?): CursorPageResponseDirectConversationResponse {
                if (!answered) slow.await()

                return CursorPageResponseDirectConversationResponse(if (q.isNullOrEmpty()) listOf(chat)
                    else listOf(found), null)
            }
        }

        val cache = MessagingCacheStore(folder.root, { 7L }, Json, mainDispatcherRule.dispatcher)
        val model = MailboxViewModel(ConversationRepository(api, cache), live(), outbox(), pages.directory,
            SavedStateHandle())

        model.onAction(MailboxAction.Retry)
        runCurrent()
        model.onAction(MailboxAction.Search("Reader"))
        advanceUntilIdle()
        assertEquals(listOf(found), model.uiState.value.rows)

        answered = false
        model.onAction(MailboxAction.Search(null))
        runCurrent()

        assertEquals(listOf(chat), model.uiState.value.rows)
    }

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun aMailboxPageThatArrivesAfterAnAccountChangeCannotReplaceTheNewInbox() = runTest {
        val pages = MessagePagingFixture()
        var owner = 7L
        val cache = MessagingCacheStore(folder.root, { owner }, Json, mainDispatcherRule.dispatcher)
        val response = CompletableDeferred<CursorPageResponseDirectConversationResponse>()
        val api = object : DirectConversationApi by unusedApi<DirectConversationApi>() {
            override suspend fun conversations(filter: DirectConversationApi.FilterConversations?, q: String?,
                cursor: String?, limit: Int?) = response.await()
        }

        val model = MailboxViewModel(ConversationRepository(api, cache), live(), outbox(), pages.directory,
            SavedStateHandle())

        model.onAction(MailboxAction.Retry)
        runCurrent()

        owner = 9L
        response.complete(CursorPageResponseDirectConversationResponse(listOf(chat), null))
        runCurrent()

        assertNull(cache.inbox())
    }

    private fun TestScope.outbox() = outboxFixture(folder.root, FakeMessageServer()).outbox()

    private fun TestScope.live(): MessagingLiveRepository {
        val api = object : MessagingStreamApi by unusedApi<MessagingStreamApi>() {
            override suspend fun unread() = UnreadResponse(0, 0, 0, 0, 0)
        }

        return MessagingLiveRepository(api, emptyFlow(), Json, backgroundScope)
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
        for (folder in listOf(Mailbox.Inbox, Mailbox.Unread, Mailbox.Archived)) {
            val archived = folder == Mailbox.Archived
            val state = MailboxUiState(folder, rows = listOf(chat.copy(archived = archived)))
            val changed = state.changed(chat.copy(archived = !archived), MailboxCommand.Archive)
            assertEquals(emptyList<DirectConversationResponse>(), changed.rows)
        }
    }
}
