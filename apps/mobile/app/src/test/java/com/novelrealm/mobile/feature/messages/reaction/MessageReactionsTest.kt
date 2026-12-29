package com.novelrealm.mobile.feature.messages.reaction

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.ReactionResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.messageoutbox.MessageDraft
import com.novelrealm.mobile.core.data.messageoutbox.PendingMessage
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.ui.emoji.palette.ReactionCount
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class MessageReactionsTest {
    @get:Rule val compose = createComposeRule()

    private val heart = ReactionCount("❤️", 1, mine = false)
    private val laugh = ReactionCount("😂", 1, mine = true)
    private var counts by mutableStateOf(listOf(heart))

    private fun show(fontScale: Float = 1f) = compose.setContent {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
            NovelRealmTheme { MessageReactionBadge(counts, {}) }
        }
    }

    private fun badge() = compose.onNode(hasClickAction())

    @Test
    fun openingTheReactionListIsNamedAndHasAFullTouchTarget() {
        show()

        val node = badge().fetchSemanticsNode()
        val title = RuntimeEnvironment.getApplication().getString(R.string.ui_reactions_title)
        val target = with(compose.density) { 48.dp.toPx() }

        assertEquals(title, node.config[SemanticsActions.OnClick].label)
        assertTrue(node.touchBoundsInRoot.width >= target)
        assertTrue(node.touchBoundsInRoot.height >= target)
    }

    @Test
    fun theDiscStandsOutOfALightPage() {
        var page = Color.Unspecified

        compose.setContent {
            NovelRealmTheme {
                val colors = MaterialTheme.colorScheme
                SideEffect { page = colors.background }
                MessageReactionBadge(counts, {})
            }
        }

        val pixels = badge().captureToImage().toPixelMap()
        val disc = pixels[2, pixels.height / 2]

        assertTrue("The disc is $disc on a page of $page", page.luminance() - disc.luminance() > 0.1f)
    }

    @Test
    fun theReaderStandsUnderTheirOwnNameAmongTheReactions() {
        val nox = DirectMemberResponse(avatarUrl = null, id = 5, pseudo = "Nox")
        val mira = nox.copy(id = 1, pseudo = "Mira")
        val message = PendingMessage.from(MessageDraft("Your next read")).bubble(7, nox.id)
            .copy(reactions = listOf(ReactionResponse("❤️", mira.id), ReactionResponse("🔥", nox.id)))

        val reactors = message.reactors(nox, mira, "You")

        assertEquals(listOf("Mira" to true, "Nox" to false), reactors.map { it.pseudo to it.mine })
    }

    @Test
    fun theWholeHeartFitsUnderAMessageAtDoubleTextSize() {
        show(fontScale = 2f)

        val node = compose.onNodeWithText(heart.emoji, useUnmergedTree = true).fetchSemanticsNode()
        val layouts = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)

        val layout = layouts.single()
        val text = layout.multiParagraph
        assertTrue("Heart needs ${text.maxIntrinsicWidth} x ${text.height}, got ${layout.size}",
            layout.size.width >= text.maxIntrinsicWidth.toInt() && layout.size.height >= text.height.toInt())
    }

    @Test
    fun oneReactionStaysADiscAtDoubleTextSize() {
        show(fontScale = 2f)

        val size = badge().fetchSemanticsNode().size
        assertTrue("The disc is $size", size.width == size.height)
    }

    @Test
    fun oneReactionIsADiscThatEachOtherEmojiMakesLonger() {
        show()
        badge().assertWidthIsEqualTo(26.dp).assertHeightIsEqualTo(26.dp)

        compose.runOnIdle { counts = listOf(heart, laugh) }
        badge().assertWidthIsEqualTo(52.dp).assertHeightIsEqualTo(26.dp)
    }

    @Test
    fun theTotalFollowsTheEmojiOnlyWhenTheyDoNotTellIt() {
        show()

        compose.runOnIdle { counts = listOf(heart, laugh) }
        badge().assertTextEquals("❤️", "😂")

        compose.runOnIdle { counts = listOf(heart.copy(count = 2)) }
        badge().assertTextEquals("❤️", "2")

        compose.runOnIdle { counts = listOf("❤️", "😂", "🔥", "😭").map { ReactionCount(it, 1, mine = false) } }
        badge().assertTextEquals("❤️", "😂", "🔥", "4")
    }
}
