package com.novelrealm.mobile.core.designsystem.row

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Style
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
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
class NrActionRowTest {
    @get:Rule val compose = createComposeRule()

    private val cells = listOf(NrActionCell("Delete", Color.Black, {}),
        NrActionCell("Customize", Color.Black, {}, Icons.Outlined.Style, weight = 1.5f),
        NrActionCell("Share", Color.Black, {}, Icons.Outlined.Share, weight = 1.2f))

    @Test
    fun shortRowsCanGiveSpaceFromAShortLabelToALongerOne() {
        val actions = cells.mapIndexed { index, cell -> cell.copy(weight = if (index == 1) 0.5f else 1f) }

        compose.setContent {
            NovelRealmTheme { NrActionRow(actions, Modifier.width(300.dp).heightIn(max = NrSize.twoLineRow)) }
        }

        actions.forEach {
            val button = compose.onNodeWithText(it.label).getBoundsInRoot()

            assertEquals(0.dp, button.top)
            assertEquals(NrSize.touch, button.height)
        }
    }

    @Test
    fun atEveryWidthTheLabelsHoldOnOneLineClearOfTheLinesBetweenTheButtons() {
        var width by mutableIntStateOf(400)
        compose.setContent { NovelRealmTheme { NrActionRow(cells, Modifier.width(width.dp)) } }

        val oneLine = compose.onNodeWithText("Share", useUnmergedTree = true).getBoundsInRoot().height

        for (step in 200..400 step 5) {
            width = step

            for (cell in cells) {
                val button = compose.onNodeWithText(cell.label).getBoundsInRoot()
                val label = compose.onNodeWithText(cell.label, useUnmergedTree = true).getBoundsInRoot()

                assertEquals("${cell.label} at $step", oneLine, label.height)
                assertTrue("${cell.label} at $step", label.left - button.left >= NrSpace.sm)
                assertTrue("${cell.label} at $step", button.right - label.right >= NrSpace.sm)
            }
        }
    }
}
