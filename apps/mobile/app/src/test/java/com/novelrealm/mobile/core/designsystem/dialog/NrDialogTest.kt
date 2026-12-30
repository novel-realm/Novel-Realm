package com.novelrealm.mobile.core.designsystem.dialog

import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.core.designsystem.field.NrFieldEvents
import com.novelrealm.mobile.core.designsystem.field.NrFieldKind
import com.novelrealm.mobile.core.designsystem.field.NrFieldModel
import com.novelrealm.mobile.core.designsystem.field.NrTextField
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class NrDialogTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun aFieldTakesTheWidthOfTheScreenButForTheSidesAndTheMarginsOfTheDialog() {
        show()

        val field = compose.onNodeWithTag(FIELD).getUnclippedBoundsInRoot()

        assertEquals(411f - 2 * (24 + 24), (field.right - field.left).value, 1f)
    }

    @Test
    fun aFieldWithoutANameDrawsNone() {
        show()

        compose.onNodeWithText("", useUnmergedTree = true).assertDoesNotExist()
    }

    private fun show() = compose.setContent {
        NovelRealmTheme {
            NrWritingDialog(NrWritingFrame("Corriger la phrase", 24.dp), {}) {
                NrTextField(NrFieldModel(TextFieldValue("Il remit son chapeau."), "", NrFieldKind.Multiline,
                    clearable = false), NrFieldEvents({}), Modifier.height(190.dp).testTag(FIELD))
            }
        }
    }

    private companion object {
        const val FIELD = "field"
    }
}
