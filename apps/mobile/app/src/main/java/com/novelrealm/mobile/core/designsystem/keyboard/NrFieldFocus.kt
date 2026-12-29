package com.novelrealm.mobile.core.designsystem.keyboard

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed

internal enum class NrSheetField { Search, Note }

/** The last field edited in a form, kept above a window that may clear the focus while it is being replaced. */
@Stable
internal class NrFieldFocus(initial: NrSheetField?) {
    var editor by mutableStateOf(initial)

    /** The field that has the focus now. */
    var focused by mutableStateOf<NrSheetField?>(null)
        private set

    fun follow(key: NrSheetField, hasFocus: Boolean) {
        if (hasFocus) {
            editor = key
            focused = key
        } else if (focused == key) focused = null
    }
}

@Composable
internal fun rememberFieldFocus(initial: NrSheetField? = null): NrFieldFocus {
    val saver = Saver<NrFieldFocus, NrSheetField>(save = { it.editor }, restore = ::NrFieldFocus)

    return rememberSaveable(saver = saver) { NrFieldFocus(initial) }
}

/** Gives the focus back to the field [key] when it was the last edited, once its screen or its sheet is in place. */
@Composable
internal fun Modifier.nrFieldFocus(state: NrFieldFocus, key: NrSheetField): Modifier {
    val window = LocalWindowInfo.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val requester = remember { FocusRequester() }

    LaunchedEffect(window, lifecycle, state, key, window.isWindowFocused) {
        withFrameNanos { }

        lifecycle.withResumed { if (state.editor == key) requester.requestFocus() }
    }

    return focusRequester(requester).onFocusChanged { state.follow(key, it.isFocused) }
}
