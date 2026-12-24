package com.novelrealm.mobile.feature.auth.form

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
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

private const val FIELD = "field"
private const val ACTION = "action"
private const val FIELDS = 3
private const val MANY_FIELDS = 12

private val PAGE = 827.dp
private val OVER_KEYBOARD = PAGE - 300.dp

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class AuthLayoutTest {

    @get:Rule
    val compose = createComposeRule()

    private var room by mutableStateOf(PAGE)

    private fun show(fields: Int) = compose.setContent {
        NovelRealmTheme {
            Box(Modifier.height(room)) {
                AuthLayout(AuthFrame("Sign in", bar = { Part("bar", 64.dp) }, action = { Part(ACTION, 56.dp) })) {
                    repeat(fields) { Part("$FIELD$it", 64.dp) }
                }
            }
        }
    }

    private fun bounds(tag: String): DpRect = compose.onNodeWithTag(tag).getBoundsInRoot()

    @Test
    fun theKeyboardMovesTheActionAloneWhichRestsOnIt() {
        show(FIELDS)

        val fields = List(FIELDS) { "$FIELD$it" }
        val closed = fields.map(::bounds)
        assertEquals(PAGE - NrSpace.md, bounds(ACTION).bottom)

        room = OVER_KEYBOARD
        assertEquals(closed, fields.map(::bounds))
        assertEquals(OVER_KEYBOARD - NrSpace.md, bounds(ACTION).bottom)
    }

    @Test
    fun fieldsThatDoNotFitScrollAboveTheAction() {
        show(MANY_FIELDS)

        compose.onNodeWithTag("$FIELD${MANY_FIELDS - 1}").performScrollTo().assertIsDisplayed()
        assertEquals(PAGE - NrSpace.md, bounds(ACTION).bottom)
    }
}

@Composable
private fun Part(tag: String, height: Dp) = Box(Modifier.testTag(tag).fillMaxWidth().height(height))
