package com.novelrealm.mobile.core.designsystem.palette

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class NrColorPickerTest {
    @get:Rule val compose = createComposeRule()

    private var color by mutableStateOf(NrHsv(200f, 0.5f, 0.5f))
    private var settled = 0

    @Before
    fun show() = compose.setContent {
        NovelRealmTheme {
            NrColorPicker(NrColorPickerSpec("Background color", color, listOf(Color.Red, Color.Green)),
                NrColorPickerEvents({ color = it }, { settled += 1 }, {}))
        }
    }

    private val plane get() = compose.onNodeWithContentDescription("Shade")

    @Test
    fun aTouchTakesTheShadeUnderItAndCountsAsOneStep() {
        plane.performTouchInput { click(centerRight) }
        compose.waitForIdle()

        assertEquals(1f, color.saturation, 0.02f)
        assertEquals(0.5f, color.value, 0.02f)
        assertEquals(1, settled)
    }

    @Test
    fun aDragPastTheBlackCornerStopsThereAndKeepsTheHue() {
        plane.performTouchInput {
            down(center)
            moveTo(bottomLeft + Offset(-10f, 10f))
            up()
        }

        compose.waitForIdle()

        assertEquals(NrHsv(200f, 0f, 0f), color)
        assertEquals(1, settled)
    }

    @Test
    fun theArrowKeysMoveTheShadeByAStep() {
        plane.requestFocus()
        listOf(Key.DirectionRight, Key.DirectionUp).forEach { arrow ->
            plane.performKeyInput { pressKey(arrow) }
            compose.waitForIdle()
        }

        assertEquals(0.54f, color.saturation, 0.001f)
        assertEquals(0.54f, color.value, 0.001f)
    }

    @Test
    fun aScreenReaderHearsTheShadeAndMovesItEachWay() {
        val node = plane.fetchSemanticsNode().config
        val ways = node[SemanticsActions.CustomActions]

        assertEquals("Vividness 50%, lightness 50%", node[SemanticsProperties.StateDescription])
        assertEquals(listOf("More vivid", "Paler", "Lighter", "Darker"), ways.map { it.label })
        compose.runOnIdle { ways.last().action() }
        assertEquals(0.4f, color.value, 0.001f)
    }

    @Test
    fun aScreenReaderHearsTheUnitForOneDegreeAndSeveral() {
        assertEquals("1 degree", hueDescription("Hue", 1f))
        assertEquals("2 degrees", hueDescription("Hue", 2f))
    }

    @Test
    @Config(qualifiers = "fr")
    fun aFrenchScreenReaderHearsTheUnitForOneDegreeAndSeveral() {
        assertEquals("1 degré", hueDescription("Teinte", 1f))
        assertEquals("2 degrés", hueDescription("Teinte", 2f))
    }

    private fun hueDescription(label: String, hue: Float): String {
        compose.runOnIdle { color = color.copy(hue = hue) }

        val node = compose.onNodeWithContentDescription(label).fetchSemanticsNode()

        return node.config[SemanticsProperties.StateDescription]
    }

    @Test
    fun aRecentColorIsTakenWhole() {
        compose.onNodeWithContentDescription("Recent color 2").performClick()
        compose.waitForIdle()

        assertEquals(Color.Green, color.color)
        assertEquals(1, settled)
    }
}
