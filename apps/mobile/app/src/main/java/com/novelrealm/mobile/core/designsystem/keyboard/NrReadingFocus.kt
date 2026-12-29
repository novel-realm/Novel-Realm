package com.novelrealm.mobile.core.designsystem.keyboard

import androidx.compose.foundation.focusable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import com.novelrealm.mobile.core.designsystem.gesture.TouchExploration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

// TalkBack restores its own initial focus just after a window change and discards earlier focus events.
private const val WINDOW_FOCUS_MILLIS = 900L

private suspend fun FocusRequester.read(window: WindowInfo, exploring: Boolean, ready: () -> Boolean = { true }) {
    do {
        snapshotFlow { window.isWindowFocused }.first { it }

        if (exploring) delay(WINDOW_FOCUS_MILLIS)

        withFrameNanos { }
    } while (!window.isWindowFocused)

    if (ready()) requestFocus()
}

/** Give a text node focus once it is visible and its accessibility node has been published. */
@Composable
internal fun Modifier.readWhenReady(focus: FocusRequester, ready: () -> Boolean): Modifier {
    if (LocalInputModeManager.current.inputMode == InputMode.Keyboard) return this

    val current = rememberUpdatedState(ready)
    val exploring = TouchExploration.active(LocalContext.current)
    val window = LocalWindowInfo.current

    LaunchedEffect(focus) {
        snapshotFlow { current.value() }.first { it }

        focus.read(window, exploring) { current.value() }
    }

    return focusRequester(focus).focusable()
}

/** A sheet has its own window. Only its opener should take focus when the window underneath returns. */
@Stable
internal class NrSheetAnchor(window: WindowInfo, scope: CoroutineScope, show: State<() -> Unit>, exploring: Boolean) {
    private val focus = FocusRequester()
    private var pending: Job? = null

    // Under a finger the opener takes no focus: it would keep its highlight once the sheet is closed.
    val modifier = Modifier.focusRequester(focus).focusProperties { if (exploring) canFocus = true }

    val open: () -> Unit = {
        pending?.cancel()
        pending = scope.launch {
            snapshotFlow { window.isWindowFocused }.first { !it }

            focus.read(window, exploring)
        }

        show.value()
    }
}

@Composable
internal fun rememberSheetAnchor(show: () -> Unit): NrSheetAnchor {
    val window = LocalWindowInfo.current
    val scope = rememberCoroutineScope()
    val manager = LocalFocusManager.current
    val exploring = TouchExploration.active(LocalContext.current)
    val current = rememberUpdatedState {
        if (exploring) manager.clearFocus()
        show()
    }

    return remember(window, scope, exploring) { NrSheetAnchor(window, scope, current, exploring) }
}
