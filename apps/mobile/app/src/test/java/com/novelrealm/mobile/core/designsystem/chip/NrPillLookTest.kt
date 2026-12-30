package com.novelrealm.mobile.core.designsystem.chip

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.width
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class NrPillLookTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun aChipOfAPageKeepsTheLineOfMaterialInEveryState() {
        val drawn = mutableListOf<BorderStroke>()
        val material = mutableListOf<BorderStroke>()

        compose.setContent {
            NovelRealmTheme {
                for (enabled in listOf(true, false)) for (selected in listOf(true, false)) {
                    drawn += NrPillLook().border(selected, enabled)
                    material += FilterChipDefaults.filterChipBorder(enabled, selected)
                }
            }
        }

        compose.runOnIdle { assertEquals(material, drawn) }
    }

    @Test
    fun aToolStandsOutByAStrongerLineUntilItIsChosen() {
        lateinit var line: BorderStroke
        lateinit var strong: SolidColor

        compose.setContent {
            NovelRealmTheme {
                line = NrPillLook(tool = true).border(selected = false)
                strong = SolidColor(MaterialTheme.colorScheme.outline)
            }
        }

        compose.runOnIdle { assertEquals(strong, line.brush) }
    }

    @Test
    fun bringingAToolBackFromEitherEdgeLeavesTheRowInset() {
        val names = listOf("Font", "Colour", "Size and place", "Mark", "Decor", "Phrase")
        val options = names.map { NrChoice(it, it) }
        var selected by mutableStateOf(names.first())

        compose.setContent {
            NovelRealmTheme {
                NrToolChips(NrChoiceGroup(options, selected), { selected = it }, Modifier.width(220.dp).testTag("row"))
            }
        }

        val row = compose.onNodeWithTag("row").getUnclippedBoundsInRoot()
        val first = compose.onNodeWithContentDescription(selected).getUnclippedBoundsInRoot()
        val inset = (first.left - row.left).value

        selected = "Decor"
        compose.waitForIdle()

        val right = compose.onNodeWithContentDescription(selected).getUnclippedBoundsInRoot().right

        assertEquals(inset, (row.right - right).value, 1f)

        selected = "Colour"
        compose.waitForIdle()

        val left = compose.onNodeWithContentDescription(selected).getUnclippedBoundsInRoot().left

        assertEquals(inset, (left - row.left).value, 1f)
    }

    @Test
    fun aToolRowKeepsTheWholeChipInsideThePanelAtDoubleTextSize() {
        val group = NrChoiceGroup(listOf(NrChoice(1, "Letters")), 1)

        compose.setContent {
            val density = Density(LocalDensity.current.density, fontScale = 2f)

            CompositionLocalProvider(LocalDensity provides density) {
                NovelRealmTheme { NrToolChips(group, {}, Modifier.testTag("row")) }
            }
        }

        val row = compose.onNodeWithTag("row").getUnclippedBoundsInRoot()
        val chip = compose.onNodeWithContentDescription("Letters").getUnclippedBoundsInRoot()

        assertTrue("Chip $chip extends outside $row", chip.top >= row.top && chip.bottom <= row.bottom)
    }
}
