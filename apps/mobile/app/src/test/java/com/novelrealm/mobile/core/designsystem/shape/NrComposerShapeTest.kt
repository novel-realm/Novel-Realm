package com.novelrealm.mobile.core.designsystem.shape

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class NrComposerShapeTest {
    private fun outline(progress: Float, width: Float, direction: LayoutDirection = LayoutDirection.Ltr) =
        NrComposerShape(progress).createOutline(Size(width, 56f), direction, Density(1f))

    @Test
    fun thePointAtTheEndFoldsIntoTheRoundBarEvenWhenTheSpringOvershoots() {
        val closed = outline(-0.1f, 56f) as Outline.Generic
        val opening = outline(0.5f, 210f) as Outline.Generic
        val bar = outline(1.1f, 374f) as Outline.Rounded

        assertTrue(closed.bounds.right > 56f)
        assertTrue(opening.bounds.right - 210f < closed.bounds.right - 56f)
        assertEquals(374f, bar.bounds.width, 0f)
        assertEquals(28f, bar.roundRect.bottomRightCornerRadius.x, 0f)
    }

    @Test
    fun thePointMirrorsWithTheLayout() {
        val left = outline(0f, 56f, LayoutDirection.Rtl)
        val right = outline(0f, 56f)

        assertTrue(left.bounds.left < 0f)
        assertEquals(56f - right.bounds.right, left.bounds.left, 0.01f)
    }
}
