package com.novelrealm.mobile.core.designsystem.keyboard

import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class NrFieldFocusTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun theLastFieldEditedIsStillKnownOnceTheScreenIsMadeAgain() {
        val screen = StateRestorationTester(compose)
        lateinit var focus: NrFieldFocus

        screen.setContent { focus = rememberFieldFocus(NrSheetField.Search) }
        compose.runOnIdle {
            assertEquals(NrSheetField.Search, focus.editor)
            focus.editor = NrSheetField.Note
        }

        screen.emulateSavedInstanceStateRestore()

        compose.runOnIdle { assertEquals(NrSheetField.Note, focus.editor) }
    }

    @Test
    fun aFieldLeftForAnotherDoesNotTakeItsFocusAway() {
        val focus = NrFieldFocus(null)

        focus.follow(NrSheetField.Search, hasFocus = true)
        focus.follow(NrSheetField.Note, hasFocus = true)
        focus.follow(NrSheetField.Search, hasFocus = false)
        assertEquals(NrSheetField.Note, focus.focused)

        focus.follow(NrSheetField.Note, hasFocus = false)
        assertNull(focus.focused)
        assertEquals(NrSheetField.Note, focus.editor)
    }
}
