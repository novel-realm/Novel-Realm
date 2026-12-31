package com.novelrealm.mobile.feature.reader.quote.highlight

import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.TextLayoutResult
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteSelectionState

private const val REVEAL_SCALE = 0.55f
private val HorizontalPadding = NrSpace.hair

private val LineInset = NrLayout.hairline
private val CornerSize = NrSpace.xs

internal class ParagraphHighlight(
    val quote: QuoteSelectionState,
    val layout: () -> TextLayoutResult?,
    val offsets: () -> IntRange,
    val origin: () -> Offset?,
) {
    val tween = HighlightTween()
}

private class HighlightPaint(val color: Color, val padding: Offset, val corner: Float) {
    val path = Path()
}

internal fun Modifier.selectionHighlight(highlight: ParagraphHighlight, color: Color): Modifier = drawWithCache {
    val offsets = highlight.offsets()
    // The layout is measured on demand: a paragraph outside the selection never asks for it.
    val layout = if (offsets.isEmpty()) null else highlight.layout()
    val boxes = if (layout == null) emptyList() else lineBoxes(layout, offsets)

    val glide = Snapshot.withoutReadObservation {
        highlight.quote.motion.level.decorated && highlight.quote.sentenceDrag == null
    }

    highlight.tween.retarget(boxes, System.nanoTime(), glide)

    val paint = HighlightPaint(color, Offset(HorizontalPadding.toPx(), -LineInset.toPx()), CornerSize.toPx())

    onDrawBehind {
        if (highlight.tween.target.isNotEmpty()) drawBoxes(highlight, paint)
    }
}

private fun DrawScope.drawBoxes(highlight: ParagraphHighlight, paint: HighlightPaint) {
    val motion = highlight.quote.motion
    val kept = highlight.quote.keptQuotes.card != null
    val now = System.nanoTime()

    if (highlight.tween.gliding(now)) motion.followGlide()

    val reveal = if (kept) 1f else motion.reveal.value
    val grown = reveal.coerceIn(0f, 1f)
    val alpha = if (kept) 1f else motion.presence.value * grown

    if (alpha <= 0f) return

    val path = paint.path
    path.rewind()

    for (box in highlight.tween.boxesAt(now)) {
        val rect = Rect(box.rect.topLeft - paint.padding, box.rect.bottomRight + paint.padding)
        val round = rect.height / 2
        val radius = paint.corner + (round - paint.corner) * (1f - grown)
        path.addRoundRect(RoundRect(rect, CornerRadius(radius.coerceAtMost(round))))
    }

    val pivot = highlight.origin()?.takeIf { reveal != 1f } ?: path.getBounds().center

    scale(REVEAL_SCALE + (1f - REVEAL_SCALE) * reveal, pivot) {
        drawPath(path, paint.color, alpha = alpha.coerceAtMost(1f))
    }
}
