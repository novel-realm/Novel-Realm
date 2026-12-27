package com.novelrealm.mobile.core.designsystem.badge

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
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
class NrBadgedIconButtonTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun theLargestUnreadBadgeFitsInsideTheActionAtDoubleTextSize() {
        val action = NrBadgedIconSpec(Icons.Outlined.Notifications, "120 messages", "99+")

        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                NovelRealmTheme { NrBadgedIconButton(action, {}) }
            }
        }

        val text = compose.onNodeWithText("99+", useUnmergedTree = true).fetchSemanticsNode()
        val bounds = compose.onNodeWithContentDescription(action.description).fetchSemanticsNode().boundsInRoot

        assertTrue(text.positionInRoot.y >= bounds.top)
        assertTrue(text.positionInRoot.x + text.size.width <= bounds.right)
    }

    @Test
    fun theCappedBadgeDoesNotRepeatTheCountToScreenReaders() {
        val action = NrBadgedIconSpec(Icons.Outlined.Notifications, "12 notifications", "9+")
        var taps = 0

        compose.setContent { NovelRealmTheme { NrBadgedIconButton(action, { taps++ }) } }
        compose.onNodeWithText("9+").assertDoesNotExist()
        compose.onNodeWithText("9+", useUnmergedTree = true).assertExists()
        compose.onNodeWithContentDescription("12 notifications").performClick()
        compose.waitForIdle()

        assertEquals(1, taps)
    }
}
