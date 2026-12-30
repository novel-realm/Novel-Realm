package com.novelrealm.mobile.core.designsystem.surface

import android.os.Build
import android.view.View
import android.view.Window
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

enum class NrHiddenBars(internal val types: Int) {
    NONE(0),
    STATUS(WindowInsetsCompat.Type.statusBars()),
    ALL(WindowInsetsCompat.Type.systemBars()),
}

data class NrBarsLook(
    val lightBackground: Boolean,
    val hidden: NrHiddenBars = NrHiddenBars.NONE,
    val navigationScrim: Boolean = true,
)

/** The bars of the phone while the caller is composed: the look of the app, or that of a screen over it. */
@Composable
fun NrSystemBars(look: NrBarsLook) {
    val bars = rememberScreenBars() ?: return

    SideEffect(bars, look, LocalConfiguration.current) { bars.ask(look) }
    DisposableEffect(bars) { onDispose { bars.leave() } }
}

@Composable
internal fun rememberScreenBars(): ScreenBars? {
    val window = LocalActivity.current?.window ?: return null
    val view = LocalView.current

    return remember(window, view) { ScreenBars(window, view) }
}

/**
 * What one screen asks of the bars of the phone, which follow the last screen that asked. No screen puts back what it
 * found: two screens overlap while one replaces the other, and a chapter opened from another would leave the whole app
 * with the bars of that one, hidden.
 */
internal class ScreenBars(private val window: Window, private val view: View) {

    /** Whether a screen still shown has all the bars hidden, which one that replaces it can keep so. */
    val allHidden: Boolean
        get() = asked.any { (screen, look) -> screen.window === window && look.hidden == NrHiddenBars.ALL }

    fun ask(look: NrBarsLook) {
        asked[this] = look
        follow()
    }

    fun leave() {
        if (asked.remove(this) != null) follow()
    }

    private fun follow() {
        val (screen, look) = asked.entries.lastOrNull { it.key.window === window } ?: return

        screen.show(look)
    }

    private fun show(look: NrBarsLook) {
        val bars = WindowCompat.getInsetsController(window, view)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = look.navigationScrim
        }

        bars.isAppearanceLightStatusBars = look.lightBackground
        bars.isAppearanceLightNavigationBars = look.lightBackground

        if (look.hidden != NrHiddenBars.ALL) bars.show(NrHiddenBars.ALL.types and look.hidden.types.inv())

        if (look.hidden != NrHiddenBars.NONE) {
            bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            bars.hide(look.hidden.types)
        }
    }

    private companion object {
        /** In the order the screens first asked; touched on the main thread only. */
        val asked = LinkedHashMap<ScreenBars, NrBarsLook>()
    }
}
