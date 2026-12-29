package com.novelrealm.mobile.feature.reader.quote.highlight

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.text.TextLayoutResult
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.feature.reader.quote.selection.ParagraphSelection

private const val LINE_ALPHA = 0.36f

/** The line lies 5 dp under a text of 17 sp, the default of the reader, and in proportion under any other size. */
private const val LINE_DROP = 5f / 17f

internal fun Modifier.quoteLines(selection: ParagraphSelection, ink: Color): Modifier = drawWithCache {
    val ranges = selection.lines()
    val layout = if (ranges.isEmpty()) null else selection.highlight.layout()
    val thickness = NrLayout.hairline.toPx()
    val lines = layout?.run { underlines(ranges, thickness, lineDrop()) }.orEmpty()

    onDrawBehind {
        for (index in lines.indices) drawOutline(lines[index], ink, alpha = LINE_ALPHA)
    }
}

internal fun TextLayoutResult.lineDrop(): Float =
    with(layoutInput.density) { layoutInput.style.fontSize.toPx() } * LINE_DROP

internal fun TextLayoutResult.underlines(ranges: List<IntRange>, thickness: Float, offset: Float) = buildList {
    for (range in ranges) {
        if (range.first < 0 || range.last >= layoutInput.text.length || range.isEmpty()) continue

        for (line in getLineForOffset(range.first)..getLineForOffset(range.last)) {
            val selected = selectedLine(line, range) ?: continue

            selected.underline(getLineBaseline(line) + offset, thickness)?.let(::add)
        }
    }
}

private fun Path.underline(top: Float, thickness: Float): Outline? {
    val bounds = getBounds()

    return when {
        bounds.isEmpty -> null
        isConvex -> Outline.Rectangle(Rect(bounds.left, top, bounds.right, top + thickness))
        else -> {
            // A bidirectional line can have gaps between runs. Keep those gaps when flattening the selection.
            val scale = thickness / bounds.height
            val matrix = Matrix()
            matrix.translate(0f, top - bounds.top * scale)
            matrix.scale(1f, scale)
            transform(matrix)

            Outline.Generic(this)
        }
    }
}
