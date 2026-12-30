package com.novelrealm.mobile.core.designsystem.focusmenu

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.core.designsystem.menu.NrMenuItemSpec
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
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
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class NrFocusCardTest {
    @get:Rule val compose = createComposeRule()

    private var expanded by mutableStateOf(true)
    private var picture = Rect.Zero
    private val done = mutableListOf<String>()

    private fun show(height: Dp = 187.5.dp) {
        val actions = listOf("Rename", "Delete").map { NrMenuItemSpec(it, { done += it }) }

        compose.setContent {
            NovelRealmTheme {
                NrFocusCard(NrFocusCardSpec(expanded, "Half and half", actions), { expanded = false }) {
                    Box(Modifier.size(150.dp, height).onGloballyPositioned { picture = it.boundsInWindow() })
                }
            }
        }

        compose.waitForIdle()
    }

    @Test
    fun thePictureStandsWholeInTheMiddleOverItsActions() {
        show()

        val action = compose.onNodeWithText("Rename").fetchSemanticsNode().boundsInWindow

        assertEquals(action.center.x, picture.center.x, 1f)
        assertEquals(with(compose.density) { 187.5.dp.toPx() }, picture.height, 1f)
        assertTrue("The picture ends at ${picture.bottom}, the action starts at ${action.top}",
            picture.bottom < action.top)
    }

    @Test
    fun aPictureTallerThanTheWindowLeavesEveryActionItsRoom() {
        show(height = 2000.dp)

        compose.onNodeWithText("Rename").assertIsDisplayed()
        compose.onNodeWithText("Delete").assertIsDisplayed()
    }

    @Test
    fun anActionRunsOnceAndTheCardLeaves() {
        show()
        compose.onNodeWithText("Rename").performClick()
        compose.waitForIdle()

        assertEquals(listOf("Rename"), done)
        compose.onNodeWithText("Rename").assertDoesNotExist()
    }
}
