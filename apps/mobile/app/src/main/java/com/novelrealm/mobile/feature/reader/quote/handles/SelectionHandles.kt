package com.novelrealm.mobile.feature.reader.quote.handles

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.magnifier
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import com.novelrealm.mobile.core.designsystem.color.NrPigment
import com.novelrealm.mobile.core.designsystem.haptics.NrHaptics
import com.novelrealm.mobile.core.designsystem.haptics.rememberNrHaptics
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteBoundary
import com.novelrealm.mobile.feature.reader.quote.sentence.sentenceGesture
import com.novelrealm.mobile.feature.reader.style.ReaderStyle

internal val SelectionHandleDiameter = NrSize.iconMeta
private val HandleRadius = SelectionHandleDiameter / 2
private val HitRadius = NrSize.touch / 2
private val CaretWidth = NrLayout.focusStroke
private val ShadowDrop = NrLayout.hairline
private val ScrollEdge = NrSpace.section
private const val SCROLL_DP_PER_SECOND = 360f
private const val NANOS_PER_SECOND = 1_000_000_000f
private const val MAX_FRAME_SECONDS = 0.05f
private const val HELD_GROWTH = 0.22f
private const val SHADOW_ALPHA = 0.22f
private const val SHINE_ALPHA = 0.35f
private const val SHADOW_SPREAD = 1.08f

private const val SHINE_SIZE = 0.38f
private const val SHINE_SHIFT = 0.28f

@Composable
internal fun SelectionHandles(viewport: SelectionViewportState, style: ReaderStyle) {
    val color = style.selection.copy(alpha = 1f)
    val haptic = rememberNrHaptics()
    val held = viewport.drag?.boundary
    val grip by animateFloatAsState(
        targetValue = if (held != null) 1f else 0f,
        animationSpec = style.appearance.motion.selectionSpring(),
        label = "handleGrip",
    )

    val interactions = if (viewport.quote.active) Modifier.handleGestures(viewport, haptic) else Modifier

    Canvas(Modifier.fillMaxSize().then(interactions)) {
        val appear = viewport.quote.motion.handles.value

        if (appear > 0f) drawHandles(viewport, color, appear, grip)
    }

    if (viewport.drag == null && viewport.quote.sentenceDrag == null) HandleAccessibility(viewport)
    HandleScrollEffect(viewport, haptic)
}

private fun DrawScope.drawHandles(viewport: SelectionViewportState, color: Color, appear: Float, grip: Float) {
    for (boundary in QuoteBoundary.entries) {
        val handle = viewport.handle(boundary) ?: continue
        val growth = if (boundary == viewport.drag?.boundary) 1f + HELD_GROWTH * grip else 1f

        drawHandle(handle, color, appear, growth)
    }
}

private fun DrawScope.drawHandle(handle: SelectionHandle, color: Color, appear: Float, growth: Float) {
    val radius = HandleRadius.toPx()
    val center = handle.center(radius, size.width)
    val foot = handle.caret.bottomCenter
    val caretAlpha = appear.coerceIn(0f, 1f)

    drawLine(color, handle.caret.topCenter, foot, CaretWidth.toPx(), StrokeCap.Round, alpha = caretAlpha)

    val shadow = center + Offset(0f, ShadowDrop.toPx())
    val shine = center - Offset(radius, radius) * SHINE_SHIFT

    scale(appear * growth, pivot = foot) {
        drawCircle(NrPigment.black.copy(alpha = SHADOW_ALPHA), radius * SHADOW_SPREAD, shadow)
        drawLine(color, foot, center, strokeWidth = radius)
        drawCircle(color, radius, center)
        drawCircle(NrPigment.white.copy(alpha = SHINE_ALPHA), radius * SHINE_SIZE, shine)
    }
}

private fun Modifier.handleGestures(viewport: SelectionViewportState, haptic: NrHaptics): Modifier = this
    .magnifier(sourceCenter = { viewport.drag?.let { it.finger + it.grip } ?: Offset.Unspecified })
    .trackHandles(viewport, haptic)
    .scrollable(state = viewport.scroll, orientation = Orientation.Vertical, reverseDirection = true)
    .pointerInput(viewport) {
        detectTapGestures(onTap = { viewport.quote.clear() })
    }
    .sentenceGesture(viewport.quote, haptic, viewport::paragraphUnder)

private fun Modifier.trackHandles(viewport: SelectionViewportState, haptic: NrHaptics): Modifier =
    pointerInput(viewport) {
        awaitEachGesture {
            val down = awaitFirstDown(pass = PointerEventPass.Initial)

            if (!viewport.begin(down.position, HandleRadius.toPx(), HitRadius.toPx())) return@awaitEachGesture

            down.consume()

            try {
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    change.consume()

                    if (change.pressed && viewport.move(change.position)) {
                        haptic.textHandleMove()
                    }
                } while (change.pressed)
            } finally {
                viewport.release()
            }
        }
    }

@Composable
private fun HandleScrollEffect(viewport: SelectionViewportState, haptic: NrHaptics) {
    val density = LocalDensity.current
    val edge = with(density) { ScrollEdge.toPx() }
    val scrolling by remember(viewport, edge) {
        derivedStateOf { viewport.finger?.let { it.y < edge || it.y > viewport.bounds.height - edge } == true }
    }

    if (!scrolling) return

    LaunchedEffect(viewport, density) {
        val speed = density.density * SCROLL_DP_PER_SECOND
        var previous = withFrameNanos { it }

        while (scrolling) {
            val frame = withFrameNanos { it }
            val seconds = ((frame - previous) / NANOS_PER_SECOND).coerceAtMost(MAX_FRAME_SECONDS)
            previous = frame

            val finger = viewport.finger ?: break
            val step = viewport.scrollDistance(finger.y, edge, speed * seconds)

            if (step != 0f && viewport.scroll.scrollBy(step) != 0f && viewport.updateEndpoint()) {
                haptic.textHandleMove()
            }
        }
    }
}
