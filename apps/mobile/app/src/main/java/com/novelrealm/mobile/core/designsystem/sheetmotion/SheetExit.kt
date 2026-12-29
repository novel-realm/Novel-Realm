package com.novelrealm.mobile.core.designsystem.sheetmotion

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * The way out of a sheet, which its screen gives it and its buttons share. [close] tells the screen at once, and the
 * sheet slides away if a [NrSheetPresence] holds it; [leave] slides it away first, as Back does.
 */
@Stable
class NrSheetExit internal constructor(internal val hold: SheetHold, val close: () -> Unit) {
    internal fun leave(then: () -> Unit = close) = hold.slide?.invoke(then) ?: then()

    /** The way out of the same sheet, for a part of it that has more to do as it closes. */
    internal fun closing(close: () -> Unit) = NrSheetExit(hold, close)
}

/** Where a sheet stands between the screen that asks for it and the window that shows it. */
@Stable
internal class SheetHold {
    /** Whether the screen still asks for the sheet it shows. */
    var asked by mutableStateOf(true)
    var gone by mutableStateOf(false)

    /** Slides the sheet away, then runs what closes it. A dialog has none, and closes at once. */
    var slide: ((close: () -> Unit) -> Unit)? = null
}

@Composable
internal fun rememberSheetExit(close: () -> Unit): NrSheetExit {
    val hold = remember { SheetHold() }

    return remember(hold, close) { NrSheetExit(hold, close) }
}

/** Shows the sheet of [value], and keeps the last one on screen while it slides away once [value] is null. */
@Composable
internal fun <T : Any> NrSheetPresence(value: T?, close: () -> Unit, sheet: @Composable (T, NrSheetExit) -> Unit) {
    val last = remember { LastSheet<T>() }
    val exit = rememberSheetExit(close)
    val hold = exit.hold.apply {
        asked = value != null

        if (asked) gone = false
    }

    SideEffect { if (value != null) last.value = value }

    val shown = value ?: last.value.takeUnless { hold.gone } ?: return

    sheet(shown, exit)

    // On a tablet the sheet is a dialog, which has no way out to show.
    SideEffect(hold.asked) { if (!hold.asked && hold.slide == null) hold.gone = true }
}

private class LastSheet<T : Any> {
    var value: T? = null
}

/**
 * Lets the [hold] of a sheet slide its [content] away, and does it once its screen no longer asks for it. The screen
 * gets the hand back as the sheet leaves the window, without the end of its spring, which shows nothing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SlidingSheet(state: SheetState, hold: SheetHold, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val keyboard = LocalSoftwareKeyboardController.current
    val slide = remember(state, scope, view) { SheetSlide(state, scope) { it >= view.height - 1 } }

    DisposableEffect(hold, slide, keyboard) {
        val leave: (() -> Unit) -> Unit = { close ->
            keyboard?.hide()
            // A finger that catches the sheet on its way keeps it open.
            scope.launch { if (slide.leave()) close() }
        }

        hold.slide = leave
        onDispose { if (hold.slide === leave) hold.slide = null }
    }

    LeaveOnceLetGo(state, slide, hold)

    Box(Modifier.onGloballyPositioned { slide.top = it.positionInWindow().y }) { content() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LeaveOnceLetGo(state: SheetState, slide: SheetSlide, hold: SheetHold) {
    val keyboard = LocalSoftwareKeyboardController.current
    var left by remember { mutableStateOf(false) }

    LaunchedEffect(slide, hold.asked) {
        if (!hold.asked) {
            left = true
            keyboard?.hide()

            try {
                slide.leave()
            } finally {
                if (!hold.asked) hold.gone = true
            }
        } else if (left) {
            left = false
            state.show()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
private class SheetSlide(private val state: SheetState, private val scope: CoroutineScope,
    private val out: (top: Float) -> Boolean) {
    var top by mutableFloatStateOf(0f)

    /** Whether the sheet left: it stays when a finger catches it. */
    suspend fun leave(): Boolean {
        val gone = CompletableDeferred<Boolean>()
        val watch = scope.launch {
            snapshotFlow { top }.first(out)
            gone.complete(true)
        }

        scope.launch { state.hide() }.invokeOnCompletion { gone.complete(!state.isVisible) }

        return gone.await().also { watch.cancel() }
    }
}
