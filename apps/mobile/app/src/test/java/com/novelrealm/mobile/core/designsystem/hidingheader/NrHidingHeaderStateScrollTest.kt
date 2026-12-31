package com.novelrealm.mobile.core.designsystem.hidingheader

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollDispatcher
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class NrHidingHeaderStateScrollTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun aWheelThatStopsWithoutAFlingSettlesBothBarsAfterItsLastMovement() {
        val wheel = NestedScrollDispatcher()
        val child = object : NestedScrollConnection {}
        val header = NrHidingHeaderState(100f)
        val bottom = NrHidingBarState().apply { follow(header) }
        compose.mainClock.autoAdvance = false

        compose.setContent {
            Box(Modifier.nrHidingHeader(header)) {
                Box(Modifier.nestedScroll(child, wheel))
            }
        }

        fun scroll(pixels: Float) = compose.runOnIdle {
            wheel.dispatchPreScroll(Offset(0f, pixels), NestedScrollSource.UserInput)
        }

        scroll(-30f)
        compose.mainClock.advanceTimeBy(100)
        scroll(-30f)
        compose.mainClock.advanceTimeBy(100)
        assertEquals(-60f, header.offset, 0f)

        compose.mainClock.advanceTimeBy(2_000)
        assertEquals(1f, bottom.hidden, 0f)

        scroll(70f)
        compose.mainClock.advanceTimeBy(2_000)
        assertEquals(0f, header.offset, 0f)
        assertEquals(0f, bottom.hidden, 0f)
    }
}
