package com.novelrealm.mobile.core.designsystem.keyboard

import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalInputModeManager
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout

/** Keep keyboard navigation inside floating actions that share a window with the page. */
@Composable
fun Modifier.nrOverlayFocus(): Modifier {
    val focus = remember { FocusRequester() }
    val keyboard = LocalInputModeManager.current.inputMode == InputMode.Keyboard

    LaunchedEffect(keyboard) {
        if (!keyboard) return@LaunchedEffect

        // The group hands the focus to its first action, which a card has only once it is laid out.
        withFrameNanos { }
        focus.requestFocus()
    }

    return focusRequester(focus).focusProperties { onExit = { cancelFocusChange() } }.focusGroup()
}

@Composable
internal fun Modifier.nrFocusRing(ink: Color): Modifier {
    var focused by remember { mutableStateOf(false) }
    val visible = focused && LocalInputModeManager.current.inputMode == InputMode.Keyboard
    val ring = if (visible) Modifier.border(NrLayout.focusStroke, ink, NrShape.small) else Modifier

    return onFocusChanged { focused = it.isFocused }.then(ring)
}

/** Give a custom touch target keyboard access to its existing accessibility actions. */
@Composable
internal fun Modifier.nrKeyboardTarget(ink: Color, alwaysFocusable: Boolean = false,
    action: (Key) -> (() -> Boolean)?): Modifier {
    if (!alwaysFocusable && LocalInputModeManager.current.inputMode != InputMode.Keyboard) return this

    return nrFocusRing(ink).onKeyEvent { event ->
        val run = action(event.key) ?: return@onKeyEvent false

        if (event.type == KeyEventType.KeyUp) run()

        true
    }.focusable()
}
