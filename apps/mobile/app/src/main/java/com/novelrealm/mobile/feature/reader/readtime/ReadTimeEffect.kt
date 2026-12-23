package com.novelrealm.mobile.feature.reader.readtime

import android.app.Activity
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.novelrealm.mobile.feature.reader.chapter.ReaderAction
import com.novelrealm.mobile.feature.reader.page.ReaderScreenState

/**
 * Tells when the time read counts: between a resume and a pause of the reader, as Mihon counts it, and by choice only
 * while the page moves and no panel covers it. [ReadTimer] measures it.
 */
@Composable
internal fun ReadTimeEffect(screen: ReaderScreenState, onAction: (ReaderAction) -> Unit) {
    val send by rememberUpdatedState(onAction)
    val activity = LocalActivity.current
    val window = LocalWindowInfo.current

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { send(ReaderAction.Resumed) }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { send(ReaderAction.Paused) }

    LaunchedEffect(screen, window, activity) {
        snapshotFlow { screen.chrome.pageCovered || !window.isWindowFocused && !activity.sharesTheScreen }
            .collect { send(ReaderAction.Covered(it)) }
    }

    // Every movement, that of the keyboard or of an accessibility service included, not the touches alone.
    LaunchedEffect(screen) {
        snapshotFlow { screen.page.state.run { firstVisibleItemIndex to firstVisibleItemScrollOffset } }
            .collect { send(ReaderAction.Moved) }
    }
}

/**
 * Every sheet, those of the discussion and of a message sent included, is a window of its own over the reader, which
 * takes its focus. Beside another app, the reader also loses it while the member uses that app, its text in full view.
 */
private val Activity?.sharesTheScreen: Boolean get() = this?.isInMultiWindowMode == true

/** Calls [onTouch] at the start of each touch, whoever handles it. */
internal fun Modifier.onEachTouch(onTouch: () -> Unit): Modifier = pointerInput(onTouch) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        onTouch()
    }
}
