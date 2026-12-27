package com.novelrealm.mobile.core.designsystem.button

import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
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
}
