package com.novelrealm.mobile.core.designsystem.hidingheader

import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollDispatcher
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class NrQuickScrollModifierTest {
    @get:Rule val compose = createComposeRule()
    private val page = ScrollState(0)
    private var visible by mutableStateOf(true)

    private fun show(scroll: suspend () -> Unit = {}) {
        compose.setContent {
            Box(Modifier.fillMaxSize().nrQuickScroll(visible) { visible = false }.verticalScroll(page)) {
                Spacer(Modifier.height(4000.dp))
            }

            LaunchedEffect(Unit) { scroll() }
        }
    }

    @Test
    fun hidingTheControlsDoesNotCutTheDragShort() {
        show()

        val root = compose.onRoot()

        root.performTouchInput { down(center) }
        repeat(3) {
            root.performTouchInput { moveBy(Offset(0f, -160f), 16) }
            compose.waitForIdle()
        }

        assertFalse(visible)

        val before = page.value
        root.performTouchInput { moveBy(Offset(0f, -160f), 16) }
        compose.waitForIdle()
        root.performTouchInput { cancel() }

        assertEquals(before + 160, page.value)
    }

    @Test
    fun aFlingDismissesControlsEvenWhenTheDragFitsInOneFrame() {
        show()

        compose.onRoot().performTouchInput {
            down(center)
            repeat(4) { moveBy(Offset(0f, -80f), 15) }
            up()
        }

        compose.waitForIdle()

        assertTrue(page.value > 320)
        assertFalse(visible)
    }

    @Test
    fun aDelayedStepOfASlowFlingKeepsTheControls() {
        val dispatcher = NestedScrollDispatcher()
        val child = object : NestedScrollConnection {}

        compose.setContent {
            Box(Modifier.fillMaxSize().nrQuickScroll(visible) { visible = false }.nestedScroll(child, dispatcher))

            LaunchedEffect(Unit) {
                dispatcher.dispatchPreFling(Velocity(0f, -1_631f))

                for (step in listOf(-0.005f, -52.2f, -24.15f)) {
                    dispatcher.dispatchPostScroll(Offset(0f, step), Offset.Zero, NestedScrollSource.SideEffect)
                    withFrameNanos { }
                }
            }
        }

        compose.waitForIdle()

        assertTrue(visible)
    }

    @Test
    fun aJumpFollowedByAnAnimatedRevealLeavesTheControlsAlone() {
        show {
            page.scrollTo(3000)
            page.animateScrollTo(400, tween(260))
        }

        compose.waitForIdle()

        assertEquals(400, page.value)
        assertTrue(visible)
    }
}
