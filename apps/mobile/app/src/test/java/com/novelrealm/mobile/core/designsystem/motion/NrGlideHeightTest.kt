package com.novelrealm.mobile.core.designsystem.motion

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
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
class NrGlideHeightTest {
    @get:Rule val compose = createComposeRule()

    private var searching by mutableStateOf(false)
    private var room by mutableStateOf(100.dp)
    private val shown: Dp get() = compose.onNodeWithTag("glide").getUnclippedBoundsInRoot().height

    @Test
    fun aStepGlidesToItsHeightWhileAKeyboardIsFollowedAtOnce() {
        compose.setContent {
            NovelRealmTheme {
                Box(Modifier.testTag("glide").nrGlideHeight(searching)) { Box(Modifier.height(room)) }
            }
        }

        compose.runOnIdle { room = 90.dp }
        assertEquals(90f, shown.value, 1f)

        compose.mainClock.autoAdvance = false
        compose.runOnUiThread {
            searching = true
            room = 300.dp
        }

        compose.mainClock.advanceTimeByFrame()
        assertTrue("$shown at the first frame", shown < 120.dp)

        compose.mainClock.advanceTimeBy(100)
        assertTrue("$shown on its way", shown > 120.dp && shown < 300.dp)

        compose.mainClock.autoAdvance = true
        assertEquals(300f, shown.value, 1f)
    }
}
