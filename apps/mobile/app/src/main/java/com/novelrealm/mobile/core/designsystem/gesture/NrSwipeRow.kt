package com.novelrealm.mobile.core.designsystem.gesture

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import com.novelrealm.mobile.core.designsystem.haptics.rememberNrHaptics
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.designsystem.theme.materialColors
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

data class NrSwipeCommand(val label: String, val icon: ImageVector, val onCommit: () -> Unit)

/** The colours of the kit's backdrop, so that a row needs no backdrop of its own to change them. */
data class NrSwipeColors(val idle: Color, val armed: Color, val icon: Color, val armedIcon: Color)

/**
 * A [background] receives the offset at every frame of a swipe and recomposes with it; a row that only changes the
 * colours sets [colors], which the kit's backdrop reads only when the side or the armed state changes.
 */
data class NrSwipeSpec(val key: Any, val start: NrSwipeCommand? = null, val end: NrSwipeCommand? = null,
    val enabled: Boolean = true, val staticControls: Boolean = false, val hasActionMenu: Boolean = false,
    val activationDistance: Dp? = null,
    val background: (@Composable BoxScope.(NrSwipeSpec, Float, Float) -> Unit)? = null,
    val colors: NrSwipeColors? = null) {
    internal fun action(side: NrSwipeSide?): NrSwipeCommand? = when (side) {
        NrSwipeSide.Start -> start
        NrSwipeSide.End -> end
        null -> null
    }
}

@Composable
fun NrSwipeRow(swipe: NrSwipeSpec, modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    materialAppearance().NrSwipeRow(swipe, modifier, content)

@Composable
fun NrAppearance.NrSwipeRow(swipe: NrSwipeSpec, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val keyboard = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    val static = TouchExploration.active(LocalContext.current) || swipe.staticControls || keyboard
    val current by rememberUpdatedState(swipe)
    val start = swipe.start?.label?.takeIf { swipe.enabled }
    val end = swipe.end?.label?.takeIf { swipe.enabled }
    val actions = remember(start, end) { swipeActions(start, end) { current } }
    val accessibility = remember(modifier, actions) {
        modifier.fillMaxWidth().semantics(mergeDescendants = true) { customActions = actions }
    }

    val latestContent by rememberUpdatedState(content)
    val rowContent = remember(swipe.key) { movableContentOf { latestContent() } }

    key(swipe.key) {
        when {
            actions.isEmpty() -> Box(modifier) { rowContent() }
            static -> Box(accessibility.keyboardActions(swipe, keyboard)) { rowContent() }
            else -> this@NrSwipeRow.SlidingRow(swipe, accessibility, rowContent)
        }
    }
}

/** Built once per pair of labels; each action commits through the latest spec, so new lambdas rebuild nothing. */
private fun swipeActions(start: String?, end: String?, swipe: () -> NrSwipeSpec): List<CustomAccessibilityAction> =
    listOfNotNull(
        start?.let { CustomAccessibilityAction(it) { swipe().start?.onCommit?.invoke() != null } },
        end?.let { CustomAccessibilityAction(it) { swipe().end?.onCommit?.invoke() != null } },
    )

private const val SWIPE_OVERSHOOT = 1.4f

/** The drag in plain fields and the offset on screen in [shown], which only layout, drawing and the backdrop read. */
private class SwipePosition(private val scope: CoroutineScope) {
    val shown = Animatable(0f)
    var threshold by mutableFloatStateOf(1f)
        private set
    private var distance = 0f
    private var armed: NrSwipeSide? = null

    val armedSide: NrSwipeSide? get() = armedSide(distance, threshold)

    fun move(delta: Float, limit: Float, swipe: NrSwipeSpec, tick: () -> Unit) {
        threshold = limit

        val side = if (delta > 0f) NrSwipeSide.Start else NrSwipeSide.End
        val range = limit * SWIPE_OVERSHOOT
        distance = if (swipe.action(side) == null) 0f else delta.coerceIn(-range, range)

        scope.launch(start = CoroutineStart.UNDISPATCHED) { shown.snapTo(distance) }

        val next = armedSide

        if (next != null && next != armed) tick()
        armed = next
    }

    fun reset(release: AnimationSpec<Float>) {
        distance = 0f
        armed = null
        scope.launch { shown.animateTo(0f, release) }
    }
}

@Composable
private fun NrAppearance.SlidingRow(swipe: NrSwipeSpec, modifier: Modifier = Modifier,
    content: @Composable () -> Unit) {
    val current by rememberUpdatedState(swipe)
    val release by rememberUpdatedState(this@SlidingRow.motion.controlSpring<Float>())
    val haptics = rememberNrHaptics()
    val density = LocalDensity.current
    val layout = LocalLayoutDirection.current
    val direction = if (layout == LayoutDirection.Ltr) 1f else -1f
    val left = WindowInsets.systemGestures.getLeft(density, layout)
    val right = WindowInsets.systemGestures.getRight(density, layout)
    val scope = rememberCoroutineScope()
    val position = remember { SwipePosition(scope) }
    val gestures = Modifier.pointerInput(direction, left, right, swipe.start != null, swipe.end != null) {
        watchSwipe(NrSwipeInput(direction, left, right) { current.action(it) != null }, NrSwipeCallbacks(
            onMove = { delta ->
                val threshold = current.activationDistance?.toPx() ?: swipeThreshold(size.width.toFloat(),
                    NrSize.twoLineRow.toPx())
                position.move(delta, threshold, current, haptics::tick)
            },
            onRelease = { current.action(position.armedSide)?.onCommit?.invoke() },
            onCancel = { position.reset(release) },
        ))
    }

    Box(modifier.clipToBounds().then(gestures)) {
        SwipeBackdrop(swipe, position)

        Box(Modifier.offset { IntOffset(position.shown.value.roundToInt(), 0) }.fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)) {
            content()
        }
    }
}

@Composable
private fun BoxScope.SwipeBackdrop(swipe: NrSwipeSpec, position: SwipePosition) {
    val custom = swipe.background

    if (custom != null) {
        custom(swipe, position.shown.value, position.threshold)

        return
    }

    val face by remember(position) { derivedStateOf { swipeFace(position.shown.value, position.threshold) } }

    face?.let { SwipeBackground(swipe, it) }
}

@Composable
private fun Modifier.keyboardActions(swipe: NrSwipeSpec, keyboard: Boolean): Modifier {
    if (!keyboard) return this

    val start = if (LocalLayoutDirection.current == LayoutDirection.Ltr) Key.DirectionLeft else Key.DirectionRight

    return onPreviewKeyEvent { event ->
        val command = when (event.key) {
            start -> swipe.start
            Key.DirectionLeft, Key.DirectionRight -> swipe.end
            else -> null
        }

        if (event.isCtrlPressed && command != null) {
            if (event.type == KeyEventType.KeyUp) command.onCommit()
            true
        } else false
    }.focusable()
}

@Composable
private fun BoxScope.SwipeBackground(swipe: NrSwipeSpec, face: SwipeFace) {
    val look = swipe.colors ?: kitSwipeColors()
    val fill = if (face.armed) look.armed else look.idle
    val start = face.side == NrSwipeSide.Start
    Box(Modifier.matchParentSize().clearAndSetSemantics {}.drawBehind { drawRect(fill) },
        contentAlignment = if (start) Alignment.CenterStart else Alignment.CenterEnd) {
        swipe.action(face.side)?.let {
            Icon(it.icon, null, Modifier.padding(horizontal = NrSpace.lg),
                tint = if (face.armed) look.armedIcon else look.icon)
        }
    }
}

@Composable
private fun kitSwipeColors(): NrSwipeColors {
    val colors = materialColors()

    return NrSwipeColors(colors.accentSoft, colors.accentFill, MaterialTheme.colorScheme.primary, colors.onAccentFill)
}
