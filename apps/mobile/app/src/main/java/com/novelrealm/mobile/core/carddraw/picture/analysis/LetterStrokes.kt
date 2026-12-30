package com.novelrealm.mobile.core.carddraw.picture.analysis

import com.novelrealm.mobile.core.carddraw.press.CardContrast.CHANNEL

private const val MIN_CONTRAST = 60f
private const val MIN_INK = 150f
private const val INK_VARIATION = 55f
private const val WIDEST_STROKE = .07f
private const val LINE_WIDTH = .20f
private const val SHORT_LINE = .12f
private const val SHORT_STROKES = 8
private const val CENTER_LEFT = .48f
private const val CENTER_RIGHT = .52f
private const val MAX_GAP = .45f

/** A letter has two opposing edges close together, with fairly even ink between them. */
internal class LetterStrokes(private val width: Int) {
    private val ink = FloatArray(width)
    private val widest = (WIDEST_STROKE * width).toInt()

    fun count(light: FloatArray, row: Int): Int {
        light.copyInto(ink, 0, row * width, (row + 1) * width)

        val bright = strokes()

        for (x in ink.indices) ink[x] = CHANNEL - ink[x]

        return maxOf(bright, strokes())
    }

    private fun strokes(): Int {
        var first = -1
        var last = -1
        var widestGap = 0
        var count = 0
        var x = 1

        while (x < width - 1) {
            val end = if (ink[x + 1] - ink[x - 1] >= MIN_CONTRAST) strokeEnd(x) else null

            if (end != null) {
                if (first < 0) first = x else widestGap = maxOf(widestGap, x - last)

                last = end
                count++
                x = end
            }

            x++
        }

        return if (regular(first, last, widestGap, count)) count else 0
    }

    private fun regular(first: Int, last: Int, widestGap: Int, count: Int): Boolean {
        val span = last - first

        if (first > width * CENTER_LEFT || last < width * CENTER_RIGHT || widestGap > span * MAX_GAP) return false

        return span >= width * LINE_WIDTH || (count >= SHORT_STROKES && span >= width * SHORT_LINE)
    }

    private fun strokeEnd(start: Int): Int? {
        val limit = minOf(width - 2, start + widest)
        var high = ink[start]
        var low = Float.MAX_VALUE

        for (x in start + 1..limit) {
            high = maxOf(high, ink[x])

            if (ink[x - 1] - ink[x + 1] >= MIN_CONTRAST) {
                val paper = maxOf(ink[start - 1], ink[x + 1])

                return x.takeIf { high >= MIN_INK && high - paper >= MIN_CONTRAST && high - low <= INK_VARIATION }
            }

            low = minOf(low, ink[x])
        }

        return null
    }
}
