package com.novelrealm.mobile.core.ui.backstack

import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.navigation3.runtime.NavKey
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import kotlinx.serialization.Serializable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Serializable
internal data object Home : NavKey

@Serializable
internal data class Chapter(val id: Long) : NavKey

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class RouteStackRestoreTest {
    @get:Rule val compose = createComposeRule()

    private lateinit var stack: RouteStack

    @Test
    fun aScreenClosedUnderTheOthersStaysClosedAfterTheProcessIsKilled() {
        val restoration = StateRestorationTester(compose)

        restoration.setContent { stack = rememberRouteStack(Home) }
        compose.runOnIdle {
            listOf(Chapter(1), Chapter(2)).forEach(stack::push)
            stack.replaceAt(1, null)
        }

        val killed = stack
        restoration.emulateSavedInstanceStateRestore()

        compose.runOnIdle {
            assertNotSame(killed, stack)
            assertEquals(listOf(StackPlace(0, Home), StackPlace(2, Chapter(2))), stack.places)

            stack.pop()
            assertEquals(Home, stack.top)
        }
    }
}
