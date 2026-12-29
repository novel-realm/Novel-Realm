package com.novelrealm.mobile.feature.reader.quote.card

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Duration
import kotlin.math.abs
import kotlinx.coroutines.launch

private const val RESISTANCE = 8f
private const val PULL_DP = 48f
private const val FLICK_DP = 16f
private const val FLICK_DP_PER_MILLI = 0.4f

internal fun pullOffset(distance: Float): Float = if (distance > 0f) distance else distance / RESISTANCE

internal fun isDismissal(dp: Float, millis: Long): Boolean =
    dp > PULL_DP || dp > FLICK_DP && dp / millis.coerceAtLeast(1) > FLICK_DP_PER_MILLI

@Composable
internal fun Modifier.pullQuoteCard(motion: NrMotion, open: Boolean, onDismiss: () -> Unit): Modifier {
    val scope = rememberCoroutineScope()
    val pull = remember { CardPull() }
    val dismiss by rememberUpdatedState(onDismiss)

    // The card leaves from where the finger let it go, and comes back in its place.
    SideEffect(open) { if (open) pull.drag = null }

    return pointerInput(motion) {
        awaitEachGesture {
            val pulledAway = trackPull { pull.drag = it }

            if (pulledAway) dismiss()
            else scope.launch { pull.release(motion) }
        }
    }.graphicsLayer { translationY = pull.offset }
}

private class CardPull {
    private val settle = Animatable(0f)
    var drag by mutableStateOf<Float?>(null)
    val offset: Float get() = drag ?: settle.value

    suspend fun release(motion: NrMotion) {
        val end = drag ?: return

        settle.snapTo(if (motion.decorated) end else 0f)
        drag = null

        if (motion.decorated) settle.animateTo(0f, motion.effect(Duration.enter))
    }
}

private suspend fun AwaitPointerEventScope.trackPull(move: (Float) -> Unit): Boolean {
    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
    var pulled = false

    while (true) {
        val event = awaitPointerEvent(PointerEventPass.Initial)
        val point = event.changes.find { it.id == down.id } ?: return false
        val delta = point.position.y - down.position.y

        if (abs(delta) >= NrSpace.sm.toPx()) pulled = true

        if (pulled || event.changes.size > 1) event.changes.forEach { it.consume() }

        if (pulled) move(pullOffset(delta))

        if (!point.pressed) return pulled && isDismissal(delta / density, point.uptimeMillis - down.uptimeMillis)
    }
}
