package com.novelrealm.mobile.feature.messages.conversation

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import com.novelrealm.client.model.ConversationStatus
import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.messageoutbox.MessageDraft
import com.novelrealm.mobile.core.data.messageoutbox.PendingMessage
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Duration
import com.novelrealm.mobile.feature.messages.bubble.BubbleEvents
import com.novelrealm.mobile.feature.messages.entry.ConversationRemoval
import com.novelrealm.mobile.feature.messages.sharing.MessageCardNavigation
import com.novelrealm.mobile.feature.messages.thread.MessageTimeline
import com.novelrealm.mobile.feature.messages.thread.TimelineSlots
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

internal val testNavigation = ConversationNavigation({}, {}, {}, {}, {},
    MessageCardNavigation({ error("No library") }, { null }), { _, _ -> })

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class ConversationScreenTest {
    @get:Rule val screen = ScreenshotRule()

    @Test
    fun onlyANewIncomingMessageIsLiveAtTheEndOfTheConversation() {
        val chat = DirectConversationResponse(archived = false, id = 8, lastMessage = null,
            member = DirectMemberResponse(avatarUrl = null, id = 2, pseudo = "Margaux"), muted = false, pinned = false,
            status = ConversationStatus.ACTIVE, unreadCount = 0, closed = false)
        val old = PendingMessage.from(MessageDraft("History")).bubble(chat.id, chat.member.id).copy(id = 5)
        val fresh = PendingMessage.from(MessageDraft("A quiet library")).bubble(chat.id, chat.member.id).copy(id = 6)
        val state = mutableStateOf(ConversationUiState(chat = chat, messages = listOf(old), loading = false))
        val live = SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)
        val announced = live and hasContentDescription("Margaux,", substring = true)

        val events = BubbleEvents({}, testNavigation, {}, {}, {})

        screen.show { MessageTimeline(state.value, events, TimelineSlots {}) }

        screen.compose.onAllNodes(announced).assertCountEquals(0)

        screen.compose.runOnIdle { state.value = state.value.copy(messages = listOf(old, fresh)) }
        screen.compose.onAllNodes(announced).assertCountEquals(1)
        screen.compose.onNode(live and hasContentDescription("A quiet library", substring = true)).assertIsDisplayed()

        val edited = fresh.copy(editedAt = "2026-12-26T12:03:10Z")

        screen.compose.runOnIdle { state.value = state.value.copy(messages = listOf(old, edited)) }
        screen.compose.onAllNodes(announced).assertCountEquals(0)

        screen.compose.runOnIdle { state.value = state.value.copy(messages = listOf(old)) }
        screen.compose.onAllNodes(announced).assertCountEquals(0)
    }

    @Test
    fun readingInsideTheNewestMessageKeepsThePlaceAndAnnouncesOnlyTheWaitingCount() {
        val peer = DirectMemberResponse(avatarUrl = null, id = 2, pseudo = "Margaux")
        val chat = DirectConversationResponse(archived = false, id = 8, lastMessage = null, member = peer,
            muted = false, pinned = false, status = ConversationStatus.ACTIVE, unreadCount = 0)
        val long = PendingMessage.from(MessageDraft("Another page\n".repeat(100)))
            .bubble(chat.id, peer.id).copy(id = 5, clientId = null)
        val next = long.copy(id = 6, text = "Finished?")
        val state = mutableStateOf(ConversationUiState(chat = chat, messages = listOf(long), loading = false))
        val events = BubbleEvents({}, testNavigation, {}, {}, {})
        val live = SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)
        val compose = screen.compose

        screen.show { MessageTimeline(state.value, events, TimelineSlots {}) }
        compose.onRoot().performTouchInput { swipeDown(durationMillis = 750) }
        compose.runOnIdle { state.value = state.value.copy(messages = listOf(long, next)) }

        val label = compose.activity.resources.getQuantityString(R.plurals.kit_jump_message_count, 1, "1")
        compose.onNode(live and hasContentDescription(label)).assertIsDisplayed().performClick()
        compose.onNodeWithText("Finished?", useUnmergedTree = true).assertIsDisplayed()
        compose.onAllNodes(live and hasContentDescription("Finished?", substring = true)).assertCountEquals(0)
    }

    @Test
    fun anIncomingMessageMovesThePreviousLineAndSettlesWithinTheKitDuration() {
        val chat = DirectConversationResponse(archived = false, id = 8, lastMessage = null,
            member = DirectMemberResponse(avatarUrl = null, id = 2, pseudo = "Margaux"), muted = false, pinned = false,
            status = ConversationStatus.ACTIVE, unreadCount = 0, closed = true)
        val messages = (1L..21L).map { id ->
            PendingMessage.from(MessageDraft("Note $id")).bubble(chat.id, chat.member.id).copy(id = id)
        }

        val state = mutableStateOf(ConversationUiState(chat = chat, messages = messages.dropLast(1), loading = false))
        val compose = screen.compose

        screen.show { ConversationContent(state.value, testNavigation) {} }

        val previous = compose.onNodeWithText("Note 20", useUnmergedTree = true)
        val start = previous.fetchSemanticsNode().boundsInRoot.top

        compose.mainClock.autoAdvance = false
        compose.runOnIdle { state.value = state.value.copy(messages = messages) }
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(Duration.normal / 2L)

        val moving = previous.fetchSemanticsNode().boundsInRoot.top

        compose.mainClock.advanceTimeBy(Duration.normal / 2L)

        val settled = previous.fetchSemanticsNode().boundsInRoot.top

        compose.mainClock.advanceTimeBy(Duration.pulse.toLong())
        assertTrue(moving < start)
        assertTrue(moving > settled)
        assertEquals(settled, previous.fetchSemanticsNode().boundsInRoot.top)
    }

    @Test
    fun onlyADeletionOrARefusalLeavesAnOperationForTheMailboxToUndo() {
        assertNull(ConversationExit.Blocked.pendingRemoval(3))
        assertEquals(ConversationRemoval(3, refuse = false), ConversationExit.Delete.pendingRemoval(3))
        assertEquals(ConversationRemoval(3, refuse = true), ConversationExit.Refuse.pendingRemoval(3))
    }

    @Test
    fun theInboxMemberShowsWhileLoadingWithoutEnablingConversationActions() {
        val peer = DirectMemberResponse(avatarUrl = null, id = 2, pseudo = "Margaux")
        val navigation = testNavigation.copy(preview = peer)
        val state = mutableStateOf(ConversationUiState())
        val compose = screen.compose
        val title = compose.activity.getString(R.string.messages_conversation_title)
        val info = compose.activity.getString(R.string.messages_conversation_info_description)

        screen.show { ConversationContent(state.value, navigation) {} }

        compose.onNodeWithText(peer.pseudo, useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText(title).assertDoesNotExist()
        compose.onNodeWithContentDescription(info).assertDoesNotExist()

        compose.runOnIdle { state.value = ConversationUiState(loading = false, error = UiText.Raw("Unavailable")) }

        compose.onNodeWithText(peer.pseudo, useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText(title).assertIsDisplayed()
        compose.onNodeWithText("Unavailable").assertIsDisplayed()
    }

    @Test
    fun aConversationThatCouldNotRefreshKeepsItsMessagesAndOffersToReadThemAgain() {
        val chat = DirectConversationResponse(archived = false, id = 8, lastMessage = null,
            member = DirectMemberResponse(avatarUrl = null, id = 2, pseudo = "Margaux"), muted = false, pinned = false,
            status = ConversationStatus.ACTIVE, unreadCount = 0, closed = true)
        val received = PendingMessage.from(MessageDraft("Hello")).bubble(chat.id, chat.member.id).copy(id = 5)
        val state = ConversationUiState(chat = chat, messages = listOf(received), loading = false,
            error = UiText.Raw("Server down"))
        val navigation = testNavigation

        val sent = mutableListOf<ConversationAction>()

        screen.show { ConversationContent(state, navigation) { sent += it } }

        screen.compose.onNodeWithText("Hello", useUnmergedTree = true).assertIsDisplayed()
        screen.compose.onNodeWithText("Server down").assertIsDisplayed()

        sent.clear()
        screen.compose.onNodeWithText(screen.compose.activity.getString(R.string.common_retry)).performClick()

        assertEquals(listOf<ConversationAction>(ConversationAction.Refresh), sent)
    }
}
