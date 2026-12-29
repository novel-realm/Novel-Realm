package com.novelrealm.mobile.core.designsystem.keyboard

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class NrOverlayFocusTest {
    @get:Rule val compose = createComposeRule()

    private var open by mutableStateOf(false)

    @Test
    fun actionsOpenedWithTheKeyboardTakeTheFocusFromThePage() {
        lateinit var modes: InputModeManager

        compose.setContent {
            modes = LocalInputModeManager.current

            Column {
                Target("page")

                // As the card of a quote, whose content waits for the room it has.
                if (open) BoxWithConstraints(Modifier.nrOverlayFocus()) {
                    if (maxWidth >= NrSize.touch) Target("action")
                }
            }
        }

        compose.runOnIdle { modes.requestInputMode(InputMode.Keyboard) }
        compose.onNodeWithTag("page").performSemanticsAction(SemanticsActions.RequestFocus).assertIsFocused()

        compose.runOnIdle { open = true }
        compose.onNodeWithTag("action").assertIsFocused()
    }

    @Composable
    private fun Target(name: String) = Box(Modifier.size(NrSize.touch).testTag(name).focusable())
}
