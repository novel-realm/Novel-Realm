package com.novelrealm.mobile.feature.reader.quote.selection

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.style.TextAlign

/** Compose writes the box of a letter as its left, top, right and bottom. */
private const val SIDES = 4
private const val RIGHT = 2

/** Letters nearer than this touch, and a line that lacks less than this in width is not stretched. */
private const val PIXEL = 1f

/**
 * A line of a justified text where Android draws it. It widens the spaces of the line to fill the width, but measures
 * every offset as if it did not: the further in the line, the further its measure falls before the letter.
 */
internal class DrawnLine(layout: TextLayoutResult, line: Int) {
    private val start = layout.getLineStart(line)
    private val letters = 0 until layout.getLineEnd(line, visibleEnd = true) - start
    private val boxes = FloatArray(letters.count() * SIDES).also {
        layout.multiParagraph.fillBoundingBoxes(TextRange(start, start + letters.count()), it, 0)
    }

    private val top = layout.getLineTop(line)
    private val bottom = layout.getLineBottom(line)
    private val shift = layout.getLineLeft(line) - letters.minOf(::left)

    /** The spaces Android widens, from left to right, and what each of them gains. */
    private val spaces = letters.filter { layout.layoutInput.text[start + it] == ' ' }.sortedBy(::left)
    private val gain = (layout.getLineRight(line) - shift - letters.maxOf(::right))
        .let { lacking -> if (spaces.isEmpty() || lacking < PIXEL) 0f else lacking / spaces.size }

    private fun left(letter: Int) = boxes[letter * SIDES]

    private fun right(letter: Int) = boxes[letter * SIDES + RIGHT]

    /** Where a place measured at [x] is drawn. */
    fun drawn(x: Float): Float = spaces.takeWhile { left(it) < x }.fold(x + shift) { place, space ->
        place + gain * ((x - left(space)) / (right(space) - left(space))).coerceAtMost(1f)
    }

    /** Where a place drawn at [x] is measured. */
    fun measured(x: Float): Float = spaces.fold(x - shift) { place, space ->
        val into = place - left(space)
        val width = right(space) - left(space)

        if (gain == 0f || into <= 0f) place else left(space) + maxOf(into * width / (width + gain), into - gain)
    }

    /** The letters of [offsets]: one rectangle, or several when the line mixes the directions of writing. */
    fun part(offsets: IntRange): Path {
        val strips = mutableListOf<ClosedFloatingPointRange<Float>>()

        for (letter in offsets.map { it - start }.sortedBy(::left)) {
            val near = strips.lastOrNull()?.takeIf { left(letter) - it.endInclusive < PIXEL }

            if (near == null) strips += left(letter)..right(letter)
            else strips[strips.lastIndex] = near.start..maxOf(near.endInclusive, right(letter))
        }

        return Path().apply {
            for (strip in strips) addRect(Rect(drawn(strip.start), top, drawn(strip.endInclusive), bottom))
        }
    }
}

/** Null when the line is drawn as it is measured. */
internal fun TextLayoutResult.drawnLine(line: Int): DrawnLine? {
    val justified = layoutInput.style.textAlign == TextAlign.Justify

    return if (justified && getLineStart(line) < getLineEnd(line, visibleEnd = true)) DrawnLine(this, line) else null
}

internal fun TextLayoutResult.measured(point: Offset): Offset {
    val line = drawnLine(getLineForVerticalPosition(point.y)) ?: return point

    return point.copy(x = line.measured(point.x))
}

internal fun TextLayoutResult.drawnCaret(offset: Int): Rect {
    val caret = getCursorRect(offset)
    val line = drawnLine(getLineForOffset(offset)) ?: return caret

    return caret.translate(line.drawn(caret.left) - caret.left, 0f)
}
