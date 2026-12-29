package com.novelrealm.mobile.core.designsystem.sheet

import android.view.KeyEvent
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.sheetmotion.NrSheetPresence
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class AdaptiveSheetTest {
    @get:Rule val screen = ScreenshotRule()
    private var dismissed = 0

    @Test
    fun escapeDismissesTheSheetOnceFromInsideItsContent() {
        pressEscape(dismissible = true, focus = true)

        assertEquals(1, dismissed)
    }

    @Test
    fun escapeDismissesTheSheetBeforeTheFirstTab() {
        pressEscape(dismissible = true, focus = false)

        assertEquals(1, dismissed)
    }

    @Test
    fun escapeRespectsTheSameDismissalPolicyAsBack() {
        pressEscape(dismissible = false, focus = true)

        assertEquals(0, dismissed)
    }

    @Test
    fun theContentOfASheetResumesOnceTheSheetIsInPlace() {
        lateinit var content: Lifecycle

        screen.compose.mainClock.autoAdvance = false
        screen.show {
            AdaptiveSheet({}) {
                content = LocalLifecycleOwner.current.lifecycle
                Box(Modifier.size(NrSize.touch))
            }
        }

        screen.compose.mainClock.advanceTimeByFrame()
        screen.compose.runOnIdle { assertEquals(Lifecycle.State.STARTED, content.currentState) }

        screen.compose.mainClock.autoAdvance = true
        screen.compose.runOnIdle { assertEquals(Lifecycle.State.RESUMED, content.currentState) }
    }

    @Test
    fun aSheetSlidesAwayBeforeItsCrossClosesIt() {
        val clock = screen.compose.mainClock

        screen.show { NrSheet(NrSheetSpec("Send"), { dismissed++ }) { Box(Modifier.size(NrSize.touch)) } }
        clock.autoAdvance = false
        screen.compose.onNodeWithContentDescription(close).performClick()
        clock.advanceTimeByFrame()
        assertEquals(0, dismissed)

        clock.autoAdvance = true
        screen.compose.waitForIdle()
        assertEquals(1, dismissed)
    }

    @Test
    fun aSheetNoLongerAskedForKeepsWhatItShowsUntilItIsGone() {
        var asked by mutableStateOf<String?>("Kaito")
        val clock = screen.compose.mainClock

        screen.show {
            NrSheetPresence(asked, {}) { name, exit -> NrSheet(NrSheetSpec("Likes"), exit) { BasicText(name) } }
        }

        clock.autoAdvance = false
        asked = null
        repeat(2) { clock.advanceTimeByFrame() }
        screen.compose.onNodeWithText("Kaito").assertExists()

        clock.autoAdvance = true
        screen.compose.onNodeWithText("Kaito").assertDoesNotExist()

        asked = "Mira"
        screen.compose.onNodeWithText("Mira").assertExists()
    }

    @Test
    fun aSheetAskedForAgainOnItsWayOutComesBackAndCanStillSlideAway() {
        var asked by mutableStateOf<String?>("Kaito")
        val clock = screen.compose.mainClock

        screen.show {
            NrSheetPresence(asked, {}) { name, exit -> NrSheet(NrSheetSpec("Likes"), exit) { BasicText(name) } }
        }

        clock.autoAdvance = false
        asked = null
        repeat(4) { clock.advanceTimeByFrame() }
        asked = "Kaito"

        clock.autoAdvance = true
        screen.compose.onNodeWithText("Kaito").assertExists()

        clock.autoAdvance = false
        asked = null
        repeat(2) { clock.advanceTimeByFrame() }
        screen.compose.onNodeWithText("Kaito").assertExists()

        clock.autoAdvance = true
        screen.compose.onNodeWithText("Kaito").assertDoesNotExist()
    }

    private val close = RuntimeEnvironment.getApplication().getString(R.string.common_close)

    private fun pressEscape(dismissible: Boolean, focus: Boolean) {
        screen.show {
            AdaptiveSheet({ dismissed++ }, enableImplicitDismiss = dismissible) {
                Box(Modifier.size(NrSize.touch).testTag("row").focusable())
            }
        }

        if (focus) {
            screen.compose.onNodeWithTag("row").performSemanticsAction(SemanticsActions.RequestFocus).assertIsFocused()
        }

        screen.compose.runOnIdle {
            val sheet = ShadowDialog.getLatestDialog()
            sheet.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ESCAPE))
            sheet.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ESCAPE))
        }

        screen.compose.waitForIdle()
    }
}
