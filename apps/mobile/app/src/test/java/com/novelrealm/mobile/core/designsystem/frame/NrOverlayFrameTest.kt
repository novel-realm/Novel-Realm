package com.novelrealm.mobile.core.designsystem.frame

import android.graphics.Insets
import android.view.DisplayCutout
import android.view.View
import android.view.WindowInsets
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.core.designsystem.motion.NrBarEdge
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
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
class NrOverlayFrameTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun barsFillTheScreenEdgesAndKeepTheirControlsClearOfTheCutoutAndHiddenNavigationBar() {
        lateinit var view: View
        val cutout = DisplayCutout.Builder().setSafeInsets(Insets.of(0, 132, 0, 0)).build()
        val insets = WindowInsets.Builder().setDisplayCutout(cutout)
            .setInsets(WindowInsets.Type.statusBars(), Insets.of(0, 74, 0, 0))
            .setInsetsIgnoringVisibility(WindowInsets.Type.navigationBars(), Insets.of(0, 0, 0, 63))
            .setVisible(WindowInsets.Type.navigationBars(), false).build()

        compose.setContent {
            val host = LocalView.current
            SideEffect { view = host }
            NrScreen(NrFrame.Immersive(Color.White, topBar = {
                NrBarEdge.Top.NrImmersiveBar(true, NrMotion.Instant, Color.Black) {
                    Spacer(Modifier.fillMaxWidth().height(60.dp).testTag("top"))
                }
            }, bottomBar = {
                NrBarEdge.Bottom.NrImmersiveBar(true, NrMotion.Instant, Color.Black) {
                    Spacer(Modifier.fillMaxWidth().height(60.dp).testTag("bottom"))
                }
            })) {}
        }

        compose.runOnIdle { view.dispatchApplyWindowInsets(insets) }

        val pixels = compose.onRoot().captureToImage().toPixelMap()
        val top = compose.onNodeWithTag("top").fetchSemanticsNode().boundsInRoot
        val bottom = compose.onNodeWithTag("bottom").fetchSemanticsNode().boundsInRoot

        assertEquals(132f, top.top, 0f)
        assertEquals(pixels.height - 63f, bottom.bottom, 0f)
        assertEquals(Color.Black, pixels[1, 1])
        assertEquals(Color.White, pixels[1, top.bottom.toInt()])
        assertEquals(Color.Black, pixels[1, pixels.height - 1])
    }
}
