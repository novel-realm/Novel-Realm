package com.novelrealm.mobile.core.designsystem.surface

import android.content.res.Configuration
import android.view.Window
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat.Type.navigationBars
import androidx.core.view.WindowInsetsCompat.Type.statusBars
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class NrSystemBarsTest {
    @get:Rule val compose = createComposeRule()

    private val page = NrBarsLook(lightBackground = true, NrHiddenBars.ALL, navigationScrim = false)
    private val forge = NrBarsLook(lightBackground = false)
    private val image = NrBarsLook(lightBackground = false, NrHiddenBars.STATUS)

    private var app by mutableStateOf(NrBarsLook(lightBackground = true))
    private var screens by mutableStateOf(emptyList<NrBarsLook>())
    private var width by mutableIntStateOf(320)
    private lateinit var window: Window

    @Before
    fun setUp() = compose.setContent {
        window = LocalActivity.current!!.window

        val config = Configuration(LocalConfiguration.current).apply { screenWidthDp = width }

        CompositionLocalProvider(LocalConfiguration provides config) {
            NrSystemBars(app)

            for (screen in screens) key(screen) { NrSystemBars(screen) }
        }
    }

    @Test
    fun theBarsFollowTheScreenOpenedLastAndGoBackToTheAppOnceEachHasLeftInAnyOrder() {
        val moves = listOf(listOf(page), listOf(page, forge), listOf(forge), listOf(forge, page), listOf(page),
            emptyList())

        for (move in moves) {
            compose.runOnIdle { screens = move }
            compose.runOnIdle { assertEquals(move.lastOrNull() ?: app, shown()) }
        }
    }

    @Test
    fun aScreenKeepsItsBarsWhenThePhoneChangesTheThemeOfTheAppUnderIt() {
        compose.runOnIdle { screens = listOf(image) }
        compose.runOnIdle { app = NrBarsLook(lightBackground = false) }
        compose.runOnIdle { assertEquals(image, shown()) }

        compose.runOnIdle { screens = emptyList() }
        compose.runOnIdle { assertEquals(app, shown()) }
    }

    @Test
    fun theDarkEditorRestoresItsBarIconsWhenResizingResetsThemToTheLightTheme() {
        compose.runOnIdle { screens = listOf(forge) }

        compose.runOnIdle {
            val bars = WindowCompat.getInsetsController(window, window.decorView)

            bars.isAppearanceLightStatusBars = true
            bars.isAppearanceLightNavigationBars = true
            width = 411
        }

        compose.runOnIdle { assertEquals(forge, shown()) }
    }

    private fun shown(): NrBarsLook {
        val insets = ViewCompat.getRootWindowInsets(window.decorView)!!
        val hidden = when {
            !insets.isVisible(navigationBars()) -> NrHiddenBars.ALL
            !insets.isVisible(statusBars()) -> NrHiddenBars.STATUS
            else -> NrHiddenBars.NONE
        }

        val bars = WindowCompat.getInsetsController(window, window.decorView)

        return NrBarsLook(bars.isAppearanceLightStatusBars, hidden, window.isNavigationBarContrastEnforced)
    }
}
