package com.novelrealm.mobile.core.designsystem.actionpill

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val PILL = "pill"
private val NAMES = listOf("Citer", "Commenter", "Copier")
private val ICONS = listOf(Icons.Rounded.FormatQuote, Icons.Outlined.ChatBubbleOutline, Icons.Outlined.ContentCopy)

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class NrActionPillTest {
    @get:Rule val compose = createComposeRule()

    private var room by mutableStateOf(387.dp)
    private var fontScale by mutableFloatStateOf(1f)
    private var direction by mutableStateOf(LayoutDirection.Ltr)
    private var refused by mutableStateOf<String?>(null)
    private val done = mutableListOf<String>()

    @Test
    fun aThinPillGivesEachActionItsNameAndAWholeTouchTarget() {
        show()

        compose.onNodeWithTag(PILL).assertHeightIsEqualTo(56.dp)
        NAMES.forEach { name ->
            compose.onNodeWithText(name)
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
                .assertHeightIsAtLeast(NrSize.touch).assertWidthIsAtLeast(NrSize.touch).performClick()
        }

        compose.runOnIdle { assertEquals(NAMES, done) }
    }

    @Test
    fun theActionsFollowTheDirectionOfTheLayout() {
        show()
        assertEquals(NAMES, NAMES.sortedBy { compose.onNodeWithText(it).getBoundsInRoot().left })

        direction = LayoutDirection.Rtl
        assertEquals(NAMES.reversed(), NAMES.sortedBy { compose.onNodeWithText(it).getBoundsInRoot().left })
    }

    @Test
    fun everyNameShowsWholeInsideTheRoomWhateverTheSizeOfTheText() {
        show()

        for (scale in listOf(1f, 1.3f, 1.5f, 2f)) {
            for (width in listOf(387.dp, 336.dp, 296.dp)) {
                fontScale = scale
                room = width

                val taken = compose.onNodeWithTag(PILL).getBoundsInRoot().width
                assertTrue("At $scale the pill takes $taken out of $width", taken <= width)
                NAMES.forEach { assertWhole(it, "$it at $scale in $width") }
            }
        }
    }

    @Test
    fun aRefusedActionTakesNoTapAndLeavesTheOthersAtHand() {
        refused = "Citer"
        show()

        compose.onNodeWithText("Citer").assertIsNotEnabled().performClick()
        compose.onNodeWithText("Copier").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(listOf("Copier"), done) }
    }

    private fun show() {
        compose.setContent {
            val density = Density(LocalDensity.current.density, fontScale)

            CompositionLocalProvider(LocalDensity provides density, LocalLayoutDirection provides direction) {
                NovelRealmTheme {
                    Box(Modifier.widthIn(max = room)) {
                        val actions = NAMES.mapIndexed { index, name ->
                            NrPillItem(name, ICONS[index], { done += name }, enabled = name != refused)
                        }

                        NrActionPill(actions, Modifier.testTag(PILL))
                    }
                }
            }
        }
    }

    private fun assertWhole(name: String, case: String) {
        val layouts = mutableListOf<TextLayoutResult>()
        val node = compose.onNodeWithText(name, useUnmergedTree = true).fetchSemanticsNode()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)

        val layout = layouts.single()
        val needed = layout.multiParagraph.maxIntrinsicWidth
        assertEquals("Lines of $case", 1, layout.lineCount)
        assertTrue("$case needs $needed, got ${layout.size.width}", layout.size.width >= needed)
    }
}
