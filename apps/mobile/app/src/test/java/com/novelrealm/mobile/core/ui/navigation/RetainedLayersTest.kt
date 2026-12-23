package com.novelrealm.mobile.core.ui.navigation

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.metadata
import com.novelrealm.mobile.core.ui.backstack.EntryHandles
import com.novelrealm.mobile.core.ui.backstack.StackPlace
import com.novelrealm.mobile.core.ui.backstack.rememberRouteEntries
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What a screen of a tab holds, such as a deletion that still waits for its « Annuler », lives through a rotation: the
 * tabs are a back stack of their own, inside the retained screen of the shell.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class RetainedLayersTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test
    fun aRotationKeepsTheViewModelsOfTheScreensInsideARetainedOne() {
        val activity = Robolectric.buildActivity(RetainedActivity::class.java).setup()
        compose.waitForIdle()

        val before = requireNotNull(shown)
        activity.recreate()
        compose.waitForIdle()

        assertSame(before, shown)
        assertEquals(false, before.cleared)
    }
}

private data object ShellRoute : NavKey

private data object TabRoute : NavKey

private class KeptViewModel : ViewModel() {
    var cleared = false
        private set

    override fun onCleared() {
        cleared = true
    }
}

private var shown: KeptViewModel? = null

private class RetainedActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            Retained(ShellRoute) {
                Retained(TabRoute) {
                    val model = viewModel { KeptViewModel() }

                    SideEffect { shown = model }
                }
            }
        }
    }
}

@Composable
private fun Retained(route: NavKey, content: @Composable () -> Unit) {
    val handles = remember { EntryHandles() }
    val still = remember {
        SceneTransitions({ EnterTransition.None togetherWith ExitTransition.None },
            { EnterTransition.None togetherWith ExitTransition.None })
    }

    val entries = rememberRouteEntries(remember { listOf(StackPlace(0, route)) }, handles, remember {
        { shown -> NavEntry(shown, metadata = metadata { put(RetainedKey, true) }) { content() } }
    })

    RetainedDisplay(entries, {}, still)
}
