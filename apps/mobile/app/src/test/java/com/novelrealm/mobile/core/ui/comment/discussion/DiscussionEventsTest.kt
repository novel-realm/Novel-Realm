package com.novelrealm.mobile.core.ui.comment.discussion

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.ui.emoji.palette.ReactionPalette
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class DiscussionEventsTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun theEyeIsOpenUntilTheCommentIsMarkedAsASpoiler() {
        val context = RuntimeEnvironment.getApplication()
        val state = mutableStateOf(DiscussionUiState())
        val focus = FocusRequester()
        val events = DiscussionEvents(ReactionPalette()) {
            if (it == DiscussionAction.ToggleSpoiler) state.value = state.value.copy(spoiler = !state.value.spoiler)
        }

        compose.setContent { NovelRealmTheme { ComposerInputRow(state.value, events, focus) } }

        val toggle = compose.onNodeWithContentDescription(context.getString(R.string.kit_spoiler_mark_description))
        val eye = toggle.captureToImage().toPixelMap()
        val diagonal = eye.width / 3

        assertEquals(eye[0, 0], eye[diagonal, diagonal])
        toggle.assertIsOff().performClick()

        val marked = compose.onNodeWithContentDescription(context.getString(R.string.kit_spoiler_remove_description))
        val crossed = marked.assertIsOn().captureToImage().toPixelMap()

        assertNotEquals(crossed[0, 0], crossed[diagonal, diagonal])
    }
}
