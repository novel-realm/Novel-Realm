package com.novelrealm.mobile.core.ui.lifecycle

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class ReadAgainEffectTest {
    @get:Rule val screen = ScreenshotRule()
    private val asked = MutableStateFlow(true)
    private var busy by mutableStateOf(true)
    private var reads = 0

    @Test
    fun aRequestWaitsForTheBusyPageThenIsHeardOnce() {
        screen.show { ReadAgainEffect(ReadAgain(asked) { asked.value = false }, busy) { reads++ } }
        screen.compose.waitForIdle()
        assertEquals(0, reads)

        busy = false
        screen.compose.waitForIdle()
        busy = true
        screen.compose.waitForIdle()
        busy = false
        screen.compose.waitForIdle()

        assertEquals(1, reads)
    }
}
