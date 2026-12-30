package com.novelrealm.mobile.core.designsystem.slider

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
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
class NrToolSliderTest {
    @get:Rule val compose = createComposeRule()

    private var strength by mutableFloatStateOf(0f)
    private var changes = 0
    private var settled = 0

    private fun show(fontScale: Float = 1f) = compose.setContent {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
            NovelRealmTheme {
                NrToolSlider(NrSliderSpec("Strength", "Auto", strength), {
                    strength = it
                    changes += 1
                }, Modifier.width(320.dp)) { settled += 1 }
            }
        }
    }

    @Test
    fun aWholeSlideIsManyValuesAndOneStep() {
        show()
        compose.onNodeWithContentDescription("Strength").performTouchInput { swipeRight() }
        compose.waitForIdle()

        assertTrue("Slid to $strength", strength > 0.9f)
        assertTrue("$changes values", changes > 1)
        assertEquals(1, settled)
    }

    @Test
    fun aScreenReaderHearsTheNameAndTheValueOnce() {
        show()

        val spoken = compose.onNodeWithContentDescription("Strength").fetchSemanticsNode().config

        assertEquals("Auto", spoken[SemanticsProperties.StateDescription])
    }

    @Test
    fun aLargeTextLeavesTheSliderTheWidthOfTheScreen() {
        show(fontScale = 2f)

        compose.onNodeWithContentDescription("Strength").assertWidthIsAtLeast(280.dp).assertHeightIsAtLeast(48.dp)
    }
}
