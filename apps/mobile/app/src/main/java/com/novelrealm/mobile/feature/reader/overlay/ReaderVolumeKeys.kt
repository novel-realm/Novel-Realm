// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.feature.reader.overlay

import android.view.ViewConfiguration
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.preference.reader.ReaderSettings
import com.novelrealm.mobile.feature.reader.page.ReaderScreenState
import com.novelrealm.mobile.feature.reader.style.ReaderStyle
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val HELD_SCREEN_MILLIS = 5000f

@Composable
internal fun Modifier.readerVolumeKeys(screen: ReaderScreenState, prefs: ReaderSettings, style: ReaderStyle): Modifier {
    val window = LocalWindowInfo.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    if (!prefs.volumeKeys || !screen.readingText || !window.isWindowFocused) return this

    val list = screen.page.state
    val line = with(LocalDensity.current) { style.textStyle.lineHeight.toPx() }
    val keys = remember(list) { VolumePress() }
    val turns = remember(list) { Mutex() }
    val scope = rememberCoroutineScope()

    return onPreviewKeyEvent { event ->
        val active = window.isWindowFocused && lifecycle.currentState == Lifecycle.State.RESUMED && screen.readingText

        if (!active || !event.isVolumeKey) return@onPreviewKeyEvent false

        val native = event.nativeKeyEvent
        val up = event.type == KeyEventType.KeyUp

        if (keys.accept(event.key, up, native.repeatCount, native.isCanceled)) {
            val delta = event.distance(list.layoutInfo.viewportSize.height, line, prefs.volumeKeysInverted)
            val motion = style.appearance.motion.takeIf { up }
            scope.launch { list.moveByKey(delta, motion, turns) }
        }

        true
    }
}

private suspend fun LazyListState.moveByKey(delta: Float, motion: NrMotion?, turns: Mutex) {
    if (motion?.decorated == true) {
        turns.withLock { animateScrollBy(delta, motion.effect()) }
    } else {
        scrollBy(delta)
    }
}

private val KeyEvent.isVolumeKey get() = key == Key.VolumeDown || key == Key.VolumeUp

private fun KeyEvent.distance(height: Int, line: Float, inverted: Boolean): Float {
    val distance = if (type == KeyEventType.KeyUp) (height - line).coerceAtLeast(0f)
        else height * ViewConfiguration.getKeyRepeatDelay() / HELD_SCREEN_MILLIS

    return if ((key == Key.VolumeDown) != inverted) distance else -distance
}

/** A tap moves on release. A held key moves on each repeat instead, without a final jump. */
internal class VolumePress {
    private var pressed: Key? = null
    private var held = false

    fun accept(key: Key, up: Boolean, repeats: Int, canceled: Boolean): Boolean = when {
        !up && repeats == 0 -> {
            pressed = key
            held = false
            false
        }

        key != pressed -> false
        up -> {
            pressed = null
            !canceled && !held
        }
        else -> {
            held = true
            !canceled
        }
    }
}
