package com.novelrealm.mobile.feature.socialfeed.bubblemotion

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.runtime.Composable
import androidx.compose.runtime.IntState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.novelrealm.mobile.core.designsystem.keyboard.rememberDrawerKeyboard
import com.novelrealm.mobile.core.designsystem.keyboard.rememberKeyboardOpening
import com.novelrealm.mobile.core.designsystem.spacing.NrReadingGeometry
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Duration
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.feature.socialfeed.bubble.BubbleAction
import com.novelrealm.mobile.feature.socialfeed.bubble.BubbleStage
import com.novelrealm.mobile.feature.socialfeed.bubble.BubbleUiState
import kotlin.math.abs

private const val LAYOUT_SWITCH = 0.65f
private const val FADE_RANGE = 1f - LAYOUT_SWITCH
private const val MIN_DRAG_ALPHA = 0.35f

/** One coordinate runs through the four stops, including interrupted transitions and cancelled gestures. */
@Stable
internal class BubbleMotion(val drawerInset: IntState = mutableIntStateOf(0)) {
    var progress by mutableFloatStateOf(0f)
    var tracking by mutableStateOf(false)
    var fieldFocused by mutableStateOf(false)

    val opening get() = progress.coerceIn(0f, 1f)
    val writing get() = (progress - BubbleStage.Bar.ordinal).coerceIn(0f, 1f)
    val expansion get() = (progress - BubbleStage.Writing.ordinal).coerceIn(0f, 1f)

    // Stretch the frame, then change reading width once, where the two layouts fade through.
    val stretch get() = (expansion / LAYOUT_SWITCH).coerceAtMost(1f)
    val full get() = expansion >= LAYOUT_SWITCH
    val contentAlpha get() = (abs(expansion - LAYOUT_SWITCH) / FADE_RANGE).coerceIn(MIN_DRAG_ALPHA, 1f)
}

@Composable
internal fun rememberBubbleMotion(state: BubbleUiState, send: (BubbleAction) -> Unit): BubbleMotion {
    val inset = rememberDrawerKeyboard(state.active, state.sheet != null)
    val motion = remember(inset) { BubbleMotion(inset) }
    val policy = materialAppearance().motion
    val target = state.stage.ordinal.toFloat()
    val dispatch by rememberUpdatedState(send)

    LaunchedEffect(target, motion.tracking, policy) {
        if (motion.tracking) return@LaunchedEffect

        if (policy.decorated && motion.progress != target) {
            animate(motion.progress, target, animationSpec = policy.effect(Duration.enter)) { value, _ ->
                motion.progress = value
            }
        }

        motion.progress = target

        if (target == 0f) dispatch(BubbleAction.Settled)
    }

    val enabled = state.active && state.sheet == null && !state.publishing

    FollowKeyboard(motion, state.ownsKeyboard() && !state.full && motion.fieldFocused, send)
    BubbleBack(motion, enabled, send)

    return motion
}

// The search drawer's IME can still be raised until focus returns to the editor window.
@Composable
@ReadOnlyComposable
internal fun BubbleUiState.ownsKeyboard() =
    active && sheet == null && !publishing && LocalWindowInfo.current.isWindowFocused

@Composable
private fun BubbleBack(motion: BubbleMotion, enabled: Boolean, send: (BubbleAction) -> Unit) {
    val policy = materialAppearance().motion

    PredictiveBackHandler(enabled) { events ->
        val start = motion.progress

        try {
            motion.tracking = true
            events.collect { if (policy.decorated) motion.progress = start * (1f - it.progress) }
            send(BubbleAction.Close)
        } finally {
            motion.tracking = false
        }
    }
}

/** Android gives Back to the IME first. A compact editor follows it closed, including a cancelled swipe. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FollowKeyboard(motion: BubbleMotion, compact: Boolean, send: (BubbleAction) -> Unit) {
    val opening = rememberKeyboardOpening()
    val target = WindowInsets.imeAnimationTarget
    val density = LocalDensity.current
    val lifecycle = LocalLifecycleOwner.current
    val close by rememberUpdatedState(send)

    LaunchedEffect(compact, lifecycle, opening) {
        if (!compact) return@LaunchedEffect

        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val slide = KeyboardSlide(motion)

            try {
                snapshotFlow { opening() to target.getBottom(density) }.collect { (fraction, end) ->
                    if (slide.advance(fraction, end)) close(BubbleAction.Close)
                }
            } finally {
                slide.finish()
            }
        }
    }
}

internal class KeyboardSlide(private val motion: BubbleMotion) {
    private var raised = false
    private var start: Float? = null

    fun advance(fraction: Float, end: Int): Boolean {
        if (fraction == 1f) raised = true

        if (raised && end == 0 && !motion.tracking) start = motion.progress

        val before = start ?: return false

        motion.tracking = true
        motion.progress = before * fraction

        if (fraction == 1f && end > 0) finish()

        return fraction == 0f
    }

    fun finish() {
        if (start != null) motion.tracking = false

        start = null
    }
}

@Composable
internal fun Modifier.bubbleDrag(motion: BubbleMotion, stage: BubbleStage, send: (BubbleAction) -> Unit): Modifier {
    val travel = with(LocalDensity.current) { NrReadingGeometry.swipeTravel.toPx() }
    val source = stage.ordinal.toFloat()
    val drag = rememberDraggableState { delta ->
        motion.progress = (motion.progress - delta / travel).coerceIn(source - 1f, source + 1f)
            .coerceIn(0f, BubbleStage.Full.ordinal.toFloat())
    }

    return draggable(drag, Orientation.Vertical, enabled = stage != BubbleStage.Disc,
        onDragStarted = { motion.tracking = true }, onDragStopped = {
            val distance = motion.progress - source

            motion.tracking = false

            when {
                distance > DRAG_THRESHOLD -> send(BubbleAction.Resize(true))
                distance < -DRAG_THRESHOLD && stage == BubbleStage.Full -> send(BubbleAction.Resize(false))
                distance < -DRAG_THRESHOLD -> send(BubbleAction.Close)
            }
        })
}

private const val DRAG_THRESHOLD = 0.35f
