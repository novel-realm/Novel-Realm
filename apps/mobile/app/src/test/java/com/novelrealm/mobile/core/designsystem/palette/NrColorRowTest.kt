package com.novelrealm.mobile.core.designsystem.palette

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class NrColorRowTest {
    @get:Rule val compose = createComposeRule()

    /** A colour as a screen may name it: no value a phone can save, and nothing at all for the automatic one. */
    private class Tint

    private val gold = Tint()
    private var chosen by mutableStateOf<Tint?>(null)
    private var picks = 0

    @Test
    fun theAutomaticChoiceThePickerAndAnyColorStandInOneRow() {
        val choices = listOf<NrColorChoice<Tint?>>(NrColorChoice(null, "Auto", Color.Red, Color.White),
            NrColorChoice(gold, "Gold", Color.Yellow))

        compose.setContent {
            NovelRealmTheme {
                NrColorRow(NrColorRowSpec("Letters", choices, chosen), { chosen = it }, { picks += 1 })
            }
        }

        compose.onNodeWithContentDescription("Auto").assertIsSelected()
        compose.onNodeWithContentDescription("Pick a color").performClick()
        compose.onNodeWithContentDescription("Gold").performClick().assertIsSelected()
        assertEquals(gold to 1, chosen to picks)
    }

    @Test
    fun aChosenColourAlreadyInViewLeavesAutoAtTheStart() {
        val choices = listOf(NrColorChoice(0, "Auto", Color.Red, Color.White)) +
            List(12) { NrColorChoice(it + 1, "Colour $it", Color.Blue) }

        compose.setContent {
            NovelRealmTheme {
                NrColorRow(NrColorRowSpec("Ink", choices, 1), {}, {}, Modifier.width(300.dp))
            }
        }

        compose.onNodeWithContentDescription("Colour 0").assertIsDisplayed().assertIsSelected()
        compose.onNodeWithContentDescription("Auto").assertIsDisplayed()
    }
}
