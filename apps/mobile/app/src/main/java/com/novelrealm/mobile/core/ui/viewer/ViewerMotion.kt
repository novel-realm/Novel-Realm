package com.novelrealm.mobile.core.ui.viewer

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens
import kotlinx.coroutines.launch

private const val DISMISS_VELOCITY = 1200f
private const val TRAVEL = 3f
private const val SHRINK = 0.1f
private const val ARRIVAL_SCALE = 0.96f

/**
 * The stage as a finger pulls it down: the modifier that moves it, and how far it went, from 0 to 1. [progress] reads
 * the pull, so only a layer or a draw that calls it follows the finger, never the composition.
 */
internal class Dismiss(val modifier: Modifier, private val offset: Animatable<Float, *>, private val reach: Float) {
    fun progress(): Float = (offset.value / reach).coerceIn(0f, 1f)
}

/**
 * The stage follows a finger down one for one and shrinks as it goes; released past [NrSize.expandedBar], or flung
 * down, the viewer closes, else the stage springs back. Off while [enabled] is false, when an item is zoomed in. A
 * stage that goes back to the place it came from is [shown] less and less, and leaves the pull behind it on the way.
 */
@Composable
internal fun rememberDismiss(enabled: Boolean, motion: NrMotion, shown: () -> Float = { 1f },
    onClose: () -> Unit): Dismiss {
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    val threshold = with(LocalDensity.current) { NrSize.expandedBar.toPx() }
    val reach = threshold * TRAVEL
    val drag = rememberDraggableState { delta ->
        scope.launch { offset.snapTo((offset.value + delta).coerceAtLeast(0f)) }
    }

    val back = motion.returnSpring<Float>()
    val modifier = Modifier
        .draggable(drag, Orientation.Vertical, enabled, onDragStopped = { velocity ->
            if (offset.value > threshold || velocity > DISMISS_VELOCITY) onClose() else offset.animateTo(0f, back)
        })
        .graphicsLayer {
            val scale = 1f - SHRINK * (offset.value / reach).coerceIn(0f, 1f) * shown()
            translationY = offset.value * shown()
            scaleX = scale
            scaleY = scale
        }

    return Dismiss(modifier, offset, reach)
}

/** The stage arriving: it fades in and grows to its size; with reduced motion it only fades. */
@Composable
internal fun Modifier.arrival(motion: NrMotion): Modifier {
    val shown = remember { Animatable(if (motion == NrMotion.Instant) 1f else 0f) }
    val full = motion == NrMotion.Full

    LaunchedEffect(Unit) {
        val duration = if (full) NrSharedTokens.Duration.enter else NrSharedTokens.Duration.fast
        shown.animateTo(1f, tween(duration, easing = NrSharedTokens.Curve.decelerate))
    }

    return graphicsLayer {
        val scale = if (full) ARRIVAL_SCALE + (1f - ARRIVAL_SCALE) * shown.value else 1f
        alpha = shown.value
        scaleX = scale
        scaleY = scale
    }
}
