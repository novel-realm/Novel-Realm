package com.novelrealm.mobile.feature.messages.reaction

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.ui.emoji.palette.ReactionCount
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class MessageReactionsTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun theWholeHeartFitsUnderAMessageAtDoubleTextSize() {
        val heart = ReactionCount("❤️", 1, mine = false)

        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                NovelRealmTheme { MessageReactionPill(listOf(heart), {}) }
            }
        }

        val node = compose.onNodeWithText(heart.emoji, useUnmergedTree = true).fetchSemanticsNode()
        val layouts = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)

        val layout = layouts.single()
        val text = layout.multiParagraph
        assertTrue("Heart needs ${text.maxIntrinsicWidth} x ${text.height}, got ${layout.size}",
            layout.size.width >= text.maxIntrinsicWidth.toInt() && layout.size.height >= text.height.toInt())
    }
}
