package com.novelrealm.mobile.feature.messages.bubble

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.MessageKind
import com.novelrealm.client.model.MessageShareResponse
import com.novelrealm.client.model.ReactionResponse
import com.novelrealm.mobile.core.data.messageoutbox.MessageDraft
import com.novelrealm.mobile.core.data.messageoutbox.PendingMessage
import com.novelrealm.mobile.core.designsystem.shape.NrClusterPosition
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.ui.date.LocalDay
import com.novelrealm.mobile.feature.messages.conversation.ConversationAction
import com.novelrealm.mobile.feature.messages.conversation.testNavigation
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val MESSAGE = "message"
private const val HEART = "❤️"
private val Ring = 2.dp
private val PageMargin = 16.dp
private val PageWidth = 411.dp

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class MessageBubbleTest {
    @get:Rule val compose = createComposeRule()

    private val peer = DirectMemberResponse(avatarUrl = null, id = 2, pseudo = "Kaito")
    private val message = PendingMessage.from(MessageDraft("ok")).bubble(1, peer.id).copy(id = 9)
    private val long = message.copy(text = "You are going to read it again tonight.")
    private val received = BubbleItem(message, false, NrClusterPosition.Single, peer, true,
        LocalDay(LocalDate.of(2026, 12, 29), ZoneOffset.UTC))

    private val sent = mutableListOf<ConversationAction>()
    private val listed = mutableListOf<Long>()
    private val events = BubbleEvents({ sent += it }, testNavigation, {}, { listed += it.id }, {})

    private var item by mutableStateOf(received)
    private var direction by mutableStateOf(LayoutDirection.Ltr)

    private fun reactions(vararg emoji: String) =
        emoji.mapIndexed { index, symbol -> ReactionResponse(emoji = symbol, userId = index + 1L) }

    private fun show() = compose.setContent {
        CompositionLocalProvider(LocalLayoutDirection provides direction) {
            NovelRealmTheme { MessageBubble(item, events, Modifier.testTag(MESSAGE)) }
        }
    }

    private fun bubble() = compose.onNode(hasContentDescription(item.message.text.orEmpty(), substring = true))

    private val reactionRow get() = compose.onNode(hasClickAction() and hasText(HEART))

    private fun ringedRow(): DpRect = reactionRow.getUnclippedBoundsInRoot().run {
        DpRect(left - Ring, top - Ring, right + Ring, bottom + Ring)
    }

    private val messageBottom get() = compose.onNodeWithTag(MESSAGE).getUnclippedBoundsInRoot().bottom

    @Test
    fun aHiddenChapterOpensOnlyFromTheRevealButton() {
        val chapter = MessageShareResponse(null, null, 3, null, null, 8, null, "Tides", null, null, true, true)
        item = received.copy(message = message.copy(kind = MessageKind.CHAPTER, share = chapter, text = null))
        show()

        compose.onNodeWithText("Tides", useUnmergedTree = true).performTouchInput { click() }
        compose.mainClock.advanceTimeBy(500)
        compose.runOnIdle { assertTrue(sent.none { it is ConversationAction.Reveal }) }

        compose.onNodeWithText("Afficher", useUnmergedTree = true).performTouchInput { click() }
        compose.runOnIdle {
            assertEquals(listOf(ConversationAction.Reveal(message.id)), sent.filterIsInstance<ConversationAction.Reveal>())
        }
    }

    @Test
    fun theReactionsHangOnTheLowerRightCornerWhoeverWroteTheMessage() {
        show()

        listOf(false, true).forEach { mine ->
            compose.runOnIdle { item = received.copy(message = long.copy(reactions = reactions(HEART)), mine = mine) }

            val bubble = bubble().getUnclippedBoundsInRoot()

            assertEquals(DpRect(bubble.right - 30.dp, bubble.bottom - 10.dp, bubble.right, bubble.bottom + 20.dp),
                ringedRow())
        }
    }

    @Test
    fun theReactionsHangOnTheLowerLeftCornerInARightToLeftLanguage() {
        direction = LayoutDirection.Rtl
        item = received.copy(message = long.copy(reactions = reactions(HEART)))
        show()

        assertEquals(bubble().getUnclippedBoundsInRoot().left, ringedRow().left)
    }

    @Test
    fun onlyAMessageWithReactionsTakesRoomUnderItsBubble() {
        show()
        assertEquals(bubble().getUnclippedBoundsInRoot().bottom, messageBottom)

        compose.runOnIdle { item = received.copy(message = message.copy(reactions = reactions(HEART))) }
        assertEquals(bubble().getUnclippedBoundsInRoot().bottom + 20.dp, messageBottom)
    }

    @Test
    fun aRowOfReactionsWiderThanItsMessageMovesNoBubbleAndStaysOnThePage() {
        show()

        listOf(false, true).forEach { mine ->
            compose.runOnIdle { item = received.copy(mine = mine) }

            val alone = bubble().getUnclippedBoundsInRoot()

            compose.runOnIdle {
                item = item.copy(message = message.copy(reactions = reactions(HEART, "😂", "🔥", "😭")))
            }

            val row = ringedRow()

            assertEquals(alone, bubble().getUnclippedBoundsInRoot())
            assertTrue("The row spans $row", row.left >= PageMargin && row.right <= PageWidth - PageMargin)
        }
    }

    @Test
    fun aTapOnTheReactionsOverTheBubbleListsWhoReacted() {
        item = received.copy(message = message.copy(reactions = reactions(HEART)))
        show()

        reactionRow.performTouchInput { click(Offset(centerX, 1f)) }

        compose.runOnIdle {
            assertEquals(listOf(message.id), listed)
            assertEquals(emptyList<ConversationAction>(), sent)
        }
    }

    @Test
    fun theScreenReaderCanAddAndRemoveAHeartOnlyWhileReactionsAreAvailable() {
        show()

        val offered = { bubble().fetchSemanticsNode().config[SemanticsActions.CustomActions] }
        val add = offered().single { it.label == "Réagir avec $HEART" }

        compose.runOnIdle { add.action() }
        assertEquals(listOf(ConversationAction.React(message, HEART)), sent)

        val liked = message.copy(reactions = reactions(HEART))
        compose.runOnIdle { item = received.copy(message = liked) }

        val remove = offered().single { it.label == "Retirer $HEART" }
        compose.runOnIdle { remove.action() }
        assertEquals(ConversationAction.React(liked, HEART), sent.last())

        compose.runOnIdle { item = received.copy(canReact = false) }
        assertTrue(offered().none { it.label.contains(HEART) })
    }

    @Test
    fun aLongPressBesideTheReactionsKeepsTheMessageAndItsActionsLiftedAcrossAResize() {
        item = received.copy(message = long.copy(reactions = reactions(HEART)))

        val restoration = StateRestorationTester(compose)
        restoration.setContent { NovelRealmTheme { MessageBubble(item, events) } }

        bubble().performTouchInput { longClick(centerLeft) }
        compose.onNodeWithText("Répondre").assertIsDisplayed()
        restoration.emulateSavedInstanceStateRestore()

        compose.onNodeWithText("Répondre").assertIsDisplayed()
        assertTrue(sent.isEmpty())
    }
}
