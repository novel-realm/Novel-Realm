package com.novelrealm.mobile.feature.reader.quote.highlight

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.TextLayoutResult
import com.novelrealm.mobile.feature.reader.quote.selection.drawnLine

internal data class LineBox(val line: Int, val rect: Rect)

internal fun lineBoxes(layout: TextLayoutResult, offsets: IntRange): List<LineBox> {
    val first = layout.getLineForOffset(offsets.first)
    val last = layout.getLineForOffset(offsets.last)

    return (first..last).mapNotNull { line ->
        val letters = layout.selectedLine(line, offsets)?.getBounds() ?: return@mapNotNull null

        LineBox(line, Rect(letters.left, layout.getLineTop(line), letters.right, layout.getLineBottom(line)))
    }
}

internal fun TextLayoutResult.selectedLine(line: Int, offsets: IntRange): Path? {
    val start = maxOf(offsets.first, getLineStart(line))
    val end = minOf(offsets.last + 1, getLineEnd(line, visibleEnd = true))

    return if (start < end) drawnLine(line)?.part(start until end) ?: getPathForRange(start, end) else null
}

internal fun tweenBoxes(from: List<LineBox>, to: List<LineBox>, fraction: Float): List<LineBox> {
    if (fraction >= 1f || from.isEmpty() || to.isEmpty()) return to

    val before = from.associate { it.line to it.rect }
    val after = to.associate { it.line to it.rect }
    val lines = (before.keys + after.keys).sorted()

    return lines.map { line ->
        val start = before[line] ?: after.getValue(line).collapsed(towardsEnd = line < from.first().line)
        val end = after[line] ?: before.getValue(line).collapsed(towardsEnd = line < to.first().line)

        LineBox(line, lerp(start, end, fraction))
    }
}

private fun Rect.collapsed(towardsEnd: Boolean): Rect {
    val x = if (towardsEnd) right else left

    return Rect(x, top, x, bottom)
}
