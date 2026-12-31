package com.novelrealm.mobile.core.designsystem.toolpanel

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.core.designsystem.chip.NrTogglePill
import com.novelrealm.mobile.core.designsystem.choice.NrChoice
import com.novelrealm.mobile.core.designsystem.choice.NrChoiceGroup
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class NrToolSegmentsTest {
    @get:Rule val compose = createComposeRule()

    private val sides = listOf("Left", "Center", "Right", "Wide").map { NrChoice(it, it) }

    @Test
    fun theChosenSideCanBePickedAgain() {
        val picked = mutableListOf<String>()
        compose.setContent { NovelRealmTheme { NrToolSegments(NrChoiceGroup(sides, "Left"), { picked += it }) } }

        compose.onNodeWithText("Left").assertIsSelected().performClick()
        compose.onNodeWithText("Wide").performClick()
        compose.runOnIdle { assertEquals(listOf("Left", "Wide"), picked) }
    }

    @Test
    fun switchesThatGoTogetherAreEachOnOrOff() {
        val toggled = mutableListOf<Int>()
        val letters = listOf(NrTogglePill("Bold", true), NrTogglePill("Italic", true), NrTogglePill("Capitals", false))
        compose.setContent { NovelRealmTheme { NrToolSwitches(letters, { toggled += it }) } }

        compose.onNodeWithText("Italic").assertIsOn().performClick()
        compose.onNodeWithText("Capitals").performClick()
        compose.runOnIdle { assertEquals(listOf(1, 2), toggled) }
    }

    @Test
    fun everyLabelStaysWholeOnANarrowScreenAtTheLargestText() {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                NovelRealmTheme { NrToolSegments(NrChoiceGroup(sides, "Left"), {}, Modifier.width(288.dp)) }
            }
        }

        sides.forEach { side ->
            val laid = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(side.label, useUnmergedTree = true).fetchSemanticsNode()
                .config[SemanticsActions.GetTextLayoutResult].action?.invoke(laid)

            val one = laid.single()
            val room = one.layoutInput.constraints.maxWidth

            assertTrue("${side.label} is cut", one.multiParagraph.maxIntrinsicWidth <= room)
        }
    }
}
