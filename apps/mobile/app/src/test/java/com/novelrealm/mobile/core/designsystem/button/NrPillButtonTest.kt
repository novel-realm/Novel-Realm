package com.novelrealm.mobile.core.designsystem.button

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class NrPillButtonTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun overlayActionsHaveDistinctLabelsAndIndependentTargets() {
        val events = mutableListOf<String>()
        val pill = NrPillSpec("Shorten", NrPillStyle.Overlay, size = NrPillSize.Dense)
        val icon = NrIconSpec(Icons.Outlined.Close, "Remove", NrSize.iconMeta)

        compose.setContent {
            NovelRealmTheme {
                Row {
                    NrPillButton(pill, { events += "shorten" })
                    NrMediaButton(icon, { events += "remove" }, NrMediaPlacement.Card)
                }
            }
        }

        compose.onNodeWithText("Shorten")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)).performClick()
        compose.onNodeWithContentDescription("Remove").assertHeightIsAtLeast(NrSize.touch)
            .assertWidthIsAtLeast(NrSize.touch).performClick()
        compose.runOnIdle { assertEquals(listOf("shorten", "remove"), events) }
    }

    @Test
    fun aPillThatIsDoneTakesNoTap() {
        var taps = 0
        var pill by mutableStateOf(NrPillSpec("Download"))

        compose.setContent { NovelRealmTheme { NrPillButton(pill, { taps++ }) } }
        compose.onNodeWithText("Download").performClick()
        compose.runOnIdle { pill = NrPillSpec("Downloaded", done = true) }
        compose.onNodeWithText("Downloaded").assertIsNotEnabled().performClick()

        compose.runOnIdle { assertEquals(1, taps) }
    }

    @Test
    fun aPillWithoutRoomForItsLabelKeepsItsIconAndItsName() {
        var room by mutableStateOf(320.dp)
        val pill = NrPillSpec("Open the novel", NrPillStyle.Glass, size = NrPillSize.Bar, icon = Icons.Outlined.Close)

        compose.setContent { NovelRealmTheme { Box(Modifier.widthIn(max = room)) { NrPillButton(pill, {}) } } }

        val node = compose.onNodeWithContentDescription("Open the novel")
        val whole = node.getUnclippedBoundsInRoot().width
        compose.runOnIdle { room = 60.dp }
        node.assertWidthIsAtLeast(NrPillSize.Bar.height)
        compose.onNodeWithText(pill.label, useUnmergedTree = true).assertIsNotDisplayed()

        assertTrue("$whole then ${node.getUnclippedBoundsInRoot().width}",
            whole > 60.dp && node.getUnclippedBoundsInRoot().width <= NrSize.touch)
    }

    @Test
    fun twoActionsStandOneOverTheOtherWhenALabelWouldBeCut() {
        var room by mutableStateOf(400.dp)
        val share = NrPairedPill(NrPillSpec("Share", NrPillStyle.Glass, size = NrPillSize.Action)) {}
        val download = NrPairedPill(NrPillSpec("Download", NrPillStyle.Accent, size = NrPillSize.Action)) {}

        compose.setContent { NovelRealmTheme { Box(Modifier.width(room)) { NrPillPair(share, download) } } }

        val (first, second) = listOf("Share", "Download").map { compose.onNodeWithText(it) }
        assertEquals(first.getUnclippedBoundsInRoot().top, second.getUnclippedBoundsInRoot().top)
        compose.runOnIdle { room = 100.dp }

        assertTrue(second.getUnclippedBoundsInRoot().top >= first.getUnclippedBoundsInRoot().bottom)
        first.assertWidthIsEqualTo(room)
        second.assertWidthIsEqualTo(room).assertHeightIsAtLeast(NrSize.touch)
    }
}
