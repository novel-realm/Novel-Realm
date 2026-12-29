package com.novelrealm.mobile.core.designsystem.social

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private val Pressed = Color.Red

/** Paints all it is given, so that only its shape remains to be seen. */
private object FlatPress : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        object : Modifier.Node(), DrawModifierNode {
            override fun ContentDrawScope.draw() = drawRect(Pressed)
        }

    override fun equals(other: Any?) = other === this

    override fun hashCode() = System.identityHashCode(this)
}

@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class NrSocialActionTest(private val heart: Boolean) {
    @get:Rule val screen = ScreenshotRule()
    private val compose get() = screen.compose

    @Composable
    private fun NrActionPlacement.Action() {
        if (heart) NrHeart(NrHeartSpec(liked = false, count = 0), onClick = {}, onShowLikes = null)
        else NrSocialAction(Icons.Outlined.ChatBubbleOutline, "Reply", 0) {}
    }

    /** The heights painted by a press down the middle of the action, and whether its corners are painted too. */
    private fun press(placement: NrActionPlacement): Pair<IntRange, Boolean> {
        screen.show {
            CompositionLocalProvider(LocalIndication provides FlatPress) {
                Box(Modifier.padding(NrSpace.xl)) { placement.Action() }
            }
        }

        val action = compose.onNode(hasClickAction()).performTouchInput { down(center) }
        val pixels = action.captureToImage().toPixelMap()
        val painted = (0 until pixels.height).filter { pixels[pixels.width / 2, it] == Pressed }

        return painted.first()..painted.last() to (pixels[0, painted.first()] == Pressed)
    }

    @Test
    fun aPressOnAPostFillsTheTargetWithRoundCorners() {
        val (heights, square) = press(NrActionPlacement.Post)

        assertEquals(0 until with(compose.density) { 48.dp.roundToPx() }, heights)
        assertFalse(square)
    }

    @Test
    fun aPressOnAnAnswerStaysInItsRow() {
        val (heights, square) = press(NrActionPlacement.Reply)

        with(compose.density) { assertEquals(6.dp.roundToPx() until 42.dp.roundToPx(), heights) }
        assertFalse(square)
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "heart = {0}")
        fun kinds() = listOf(false, true)
    }
}
