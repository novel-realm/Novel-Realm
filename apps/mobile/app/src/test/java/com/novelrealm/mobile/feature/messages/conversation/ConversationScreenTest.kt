package com.novelrealm.mobile.feature.messages.conversation

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.novelrealm.client.model.ConversationStatus
import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.messageoutbox.MessageDraft
import com.novelrealm.mobile.core.data.messageoutbox.PendingMessage
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.emoji.palette.ReactionPalette
import com.novelrealm.mobile.feature.messages.entry.ConversationRemoval
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class ConversationScreenTest {
    @get:Rule val screen = ScreenshotRule()

    @Test
    fun onlyADeletionOrARefusalLeavesAnOperationForTheMailboxToUndo() {
        assertNull(ConversationExit.Blocked.pendingRemoval(3))
        assertEquals(ConversationRemoval(3, refuse = false), ConversationExit.Delete.pendingRemoval(3))
        assertEquals(ConversationRemoval(3, refuse = true), ConversationExit.Refuse.pendingRemoval(3))
    }

    @Test
    fun aConversationThatCouldNotRefreshKeepsItsMessagesAndOffersToReadThemAgain() {
        val chat = DirectConversationResponse(archived = false, id = 8, lastMessage = null,
            member = DirectMemberResponse(avatarUrl = null, id = 2, pseudo = "Margaux"), muted = false, pinned = false,
            status = ConversationStatus.ACTIVE, unreadCount = 0, closed = true)
        val received = PendingMessage.from(MessageDraft("Hello")).bubble(chat.id, chat.member.id).copy(id = 5)
        val state = ConversationUiState(chat = chat, messages = listOf(received), loading = false,
            error = UiText.Raw("Server down"))
        val navigation = ConversationNavigation({}, {}, {}, {}, {}, { _, _, _ -> }, { _, _ -> })
        val sent = mutableListOf<ConversationAction>()

        screen.show { ConversationContent(state, navigation, { sent += it }, ReactionPalette()) }

        screen.compose.onNodeWithText("Hello", useUnmergedTree = true).assertIsDisplayed()
        screen.compose.onNodeWithText("Server down").assertIsDisplayed()

        sent.clear()
        screen.compose.onNodeWithText(screen.compose.activity.getString(R.string.common_retry)).performClick()

        assertEquals(listOf<ConversationAction>(ConversationAction.Refresh), sent)
    }
}
