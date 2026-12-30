package com.novelrealm.mobile.feature.messages.mailbox

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.SavedStateHandle
import com.novelrealm.client.api.MessagingStreamApi
import com.novelrealm.client.model.ConversationStatus
import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.UnreadResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.account.MemberApiFixture
import com.novelrealm.mobile.core.data.anchor.refusal
import com.novelrealm.mobile.core.data.messageoutbox.FakeMessageServer
import com.novelrealm.mobile.core.data.messageoutbox.MessageDraft
import com.novelrealm.mobile.core.data.messageoutbox.MessageOutboxFixture
import com.novelrealm.mobile.core.data.messageoutbox.PendingMessage
import com.novelrealm.mobile.core.data.messageoutbox.write
import com.novelrealm.mobile.core.data.messages.MessagePagingFixture
import com.novelrealm.mobile.core.data.messages.MessagingLiveRepository
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeResult
import com.novelrealm.mobile.feature.messages.entry.MessageSessionAction
import com.novelrealm.mobile.feature.messages.entry.MessageSessionScreen
import com.novelrealm.mobile.feature.messages.entry.MessageSessionViewModel
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import com.novelrealm.mobile.testing.unusedApi
import java.io.IOException
import java.net.HttpURLConnection.HTTP_BAD_REQUEST
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class MailboxScreenTest {
    @get:Rule val screen = ScreenshotRule()
    @get:Rule val folder = TemporaryFolder()
    private val compose get() = screen.compose
    private val pages = MessagePagingFixture()
    private var opened: DirectConversationResponse? = null
    private val counts = object : MessagingStreamApi by unusedApi<MessagingStreamApi>() {
        override suspend fun unread() = UnreadResponse(0, 0, 0, 0, 0)
    }

    private val scope = CoroutineScope(UnconfinedTestDispatcher())
    private val live = MessagingLiveRepository(counts, emptyFlow(), Json, scope)
    private val session by lazy {
        MessageSessionViewModel(live, pages.conversations, outbox, MemberApiFixture().relationships)
    }

    private val server = FakeMessageServer()
    private val outbox by lazy { MessageOutboxFixture(scope, folder.root, server).outbox() }
    private val chat = DirectConversationResponse(archived = false, id = 1, lastMessage = null,
        member = DirectMemberResponse(avatarUrl = null, id = 2, pseudo = "Reader"), muted = false, pinned = false,
        status = ConversationStatus.ACTIVE, unreadCount = 0)

    @Test
    fun theSelectedRowCarriesItsMemberIntoTheConversation() {
        pages.chats = listOf(chat)
        show(MailboxFilter.All)

        compose.onNodeWithContentDescription(chat.member.pseudo, substring = true).performClick()

        assertEquals(chat, opened)
    }

    @Test
    fun aConversationStartedByTheOtherMemberShowsTheFirstShareRefusedOnThisPhone() {
        val unsent = text(R.string.messages_status_unsent)
        val refused = PendingMessage.from(MessageDraft("First")).refused()
        outbox.change(-chat.member.id) { it.with(listOf(refused)) }
        pages.chats = listOf(chat)

        show(MailboxFilter.All)

        compose.onNodeWithContentDescription(unsent, substring = true).assertIsDisplayed()
        assertEquals(listOf(refused), outbox.unsent.value.getValue(chat.id).pending)
        assertEquals(setOf(chat.id), outbox.unsent.value.keys)
    }

    @Test
    fun aFilterThatCannotLoadKeepsThePillsThatLeaveIt() {
        pages.beforeFirst = { throw IOException("offline") }
        show(MailboxFilter.Unread)
        compose.onNodeWithText(text(R.string.common_retry)).assertIsDisplayed()

        pages.beforeFirst = {}
        choose(MailboxFilter.All)

        compose.onNodeWithText(text(R.string.messages_mailbox_empty)).assertIsDisplayed()
    }

    @Test
    fun aChangeRefusedAfterTheMemberLeftItsFilterSaysSoOnTheOneTheyAreOn() {
        val answer = CompletableDeferred<Unit>()

        pages.chats = listOf(chat)
        pages.beforeUpdate = { answer.await() }

        val lists = show(MailboxFilter.All)

        compose.runOnIdle {
            lists.getValue(MailboxFilter.All).onAction(MailboxAction.Change(chat, MailboxCommand.Archive))
        }

        choose(MailboxFilter.Unread)
        compose.runOnIdle { answer.completeExceptionally(IOException("offline")) }

        compose.onNodeWithText(text(R.string.error_network_unreachable_message)).assertIsDisplayed()
        assertEquals(1, session.uiState.value.notices.size)

        // A snackbar still up when a test ends leaves the shared frame clock of Compose waiting in those that follow.
        compose.runOnIdle {
            session.uiState.value.notices.forEach {
                session.onAction(MessageSessionAction.Resolve(it.id, NrNoticeResult.Dismissed))
            }
        }

        compose.onNodeWithText(text(R.string.error_network_unreachable_message)).assertDoesNotExist()
    }

    @Test
    fun aRowSaysThatAMessageWasRefusedAndNothingOfOneThatWaits() {
        val unsent = text(R.string.messages_status_unsent)
        pages.chats = listOf(chat)
        show(MailboxFilter.All)

        write()
        compose.onNodeWithContentDescription(unsent, substring = true).assertDoesNotExist()

        server.answer = { throw refusal(HTTP_BAD_REQUEST, "") }
        compose.runOnIdle { outbox.online() }
        compose.onNodeWithContentDescription(unsent, substring = true).assertIsDisplayed()
    }

    private fun write() = compose.runOnIdle {
        outbox.write("Bonjour", chat.id)
    }

    private fun text(id: Int) = compose.activity.getString(id)

    private fun choose(filter: MailboxFilter) =
        compose.onNodeWithText(text(filter.label), useUnmergedTree = true).performScrollTo().performClick()

    private fun show(filter: MailboxFilter): Map<MailboxFilter, MailboxViewModel> {
        val lists = MailboxFilter.entries.associateWith {
            MailboxViewModel(pages.conversations, live, outbox, pages.directory,
                SavedStateHandle(mapOf("filter" to it.name)))
        }

        lists.forEach { (key, list) -> screen.provide(MailboxViewModel::class.java, list, "mailbox-${key.name}") }
        screen.show {
            MailboxScreen(MailboxNavigation({}, { opened = it }, {}), filter.name, session = session)
            MessageSessionScreen(viewModel = session)
        }

        return lists
    }
}
