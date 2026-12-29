package com.novelrealm.mobile.core.ui.backstack

import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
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
class KeyedPanelsTest {
    @get:Rule val screen = ScreenshotRule()

    private class Panel : ViewModel()

    @Test
    fun anotherKeyReleasesTheViewModelsOfTheOneBeforeButCoveringTheEntryKeepsThem() {
        val key = mutableLongStateOf(1L)
        val visible = mutableStateOf(true)
        val opened = mutableListOf<Long>()
        val released = mutableListOf<Long>()

        screen.show {
            val id = key.longValue

            if (visible.value) KeyedPanels(id) {
                viewModel<Panel> {
                    opened += id
                    Panel().apply { addCloseable { released += id } }
                }
            }
        }

        screen.compose.runOnIdle { visible.value = false }
        screen.compose.runOnIdle { visible.value = true }
        screen.compose.runOnIdle { key.longValue = 2L }
        screen.compose.runOnIdle { key.longValue = 1L }

        screen.compose.runOnIdle {
            assertEquals(listOf(1L, 2L), released)
            assertEquals(listOf(1L, 2L, 1L), opened)
        }
    }
}
