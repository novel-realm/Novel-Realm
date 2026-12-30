package com.novelrealm.mobile.feature.forge.frame

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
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
class ForgeOpeningTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun theCardKeepsRoundCornersOnItsWayFromTheSmallOneOfThePage() {
        val opening = ForgeOpening { 0.5f }

        compose.setContent {
            Box(Modifier.fillMaxSize().background(Color.White).testTag(ROOM)) {
                Box(Modifier.fillMaxSize().growing(opening) { Rect(46f, 278f, 1033f, 1512f) }.background(Color.Red))
            }
        }

        val picture = compose.onNodeWithTag(ROOM).captureToImage().toPixelMap()
        val reds = (0 until picture.height).filter { picture[picture.width / 3, it] == Color.Red }
        val corner = (0 until picture.width).first { picture[it, reds.first()] == Color.Red }
        val side = (0 until picture.width).first { picture[it, (reds.first() + reds.last()) / 2] == Color.Red }
        val density = compose.density.density

        assertEquals(18f, (corner - side) / density, 5f)
    }

    private companion object {
        const val ROOM = "room"
    }
}
