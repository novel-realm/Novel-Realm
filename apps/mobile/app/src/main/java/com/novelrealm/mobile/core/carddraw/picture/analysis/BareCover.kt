package com.novelrealm.mobile.core.carddraw.picture.analysis

import com.novelrealm.mobile.core.carddraw.press.CardBox

private const val STROKES = 8
private const val ROW_GAP = 7
private const val MIN_DENSITY = .57f
private const val STRONG_DENSITY = .75f
private const val INITIAL_GAP = .20f
private const val LINE_GAP = .11f
private const val CENTER_GUARD = .40f
private const val MARGIN = .018f
private const val LARGE_MARGIN = .033f
private const val CURVED_MARGIN = .075f
private const val INSET = .10f
private const val MANY_STROKES = 14
private const val MEDIUM_STROKES = 11
private const val SMALL_HEIGHT = 5
private const val MEDIUM_HEIGHT = 8
private const val LARGE_HEIGHT = 14
private const val FRINGE = 6
private const val FRINGE_STROKES = 5

private class TitleBand(val start: Int) {
    private var last = start
    private var count = 0
    private var peak = 0

    private val length get() = last - start + 1
    val end get() = last
    private val dense get() = peak >= MANY_STROKES

    fun include(row: Int, strokes: Int) {
        last = row
        count++
        peak = maxOf(peak, strokes)
    }

    fun follows(edge: Int, height: Int): Boolean =
        start - edge <= height * if (edge == 0 || dense) INITIAL_GAP else LINE_GAP

    // A loose, inset line can curve away from its center. Short credits also need room for descenders.
    fun margin(edge: Int, height: Int): Float = when {
        start < INSET * height -> MARGIN
        !dense -> if (edge == 0) CURVED_MARGIN else MARGIN
        edge != 0 || length < LARGE_HEIGHT || start >= LINE_GAP * height -> LARGE_MARGIN
        else -> MARGIN
    }

    fun convincing(first: Boolean): Boolean {
        val required = when {
            dense -> SMALL_HEIGHT
            peak >= MEDIUM_STROKES -> MEDIUM_HEIGHT
            else -> LARGE_HEIGHT
        }

        val density = if (first && !dense) STRONG_DENSITY else MIN_DENSITY

        return count >= required && count >= length * density
    }
}

/** Measure from both edges, keeping the central subject and at least half the height even under two titles. */
internal fun bareCover(sample: PictureSample): CardBox {
    val light = sample.brightness()
    val counter = LetterStrokes(sample.width)
    val rows = IntArray(sample.height) { row -> counter.count(light, row) }
    val top = titleDepth(rows)

    rows.reverse()

    val bottom = titleDepth(rows)
    val limit = rows.size / 2
    val excess = (top + bottom - limit).coerceAtLeast(0)
    val trim = if (excess <= rows.size * MARGIN) excess else maxOf(top, bottom)
    val trimTop = if (top < bottom) top else top - trim
    val trimBottom = if (bottom <= top) bottom else bottom - trim

    return CardBox(0f, trimTop.toFloat() / rows.size, 1f, 1f - trimBottom.toFloat() / rows.size)
}

private fun titleDepth(rows: IntArray): Int {
    val limit = (rows.size * CENTER_GUARD).toInt()
    var edge = 0
    var margin = MARGIN

    for (band in titleBands(rows, limit)) {
        if (band.convincing(edge == 0)) {
            if (!band.follows(edge, rows.size)) break

            if (band.end > limit) return 0

            margin = band.margin(edge, rows.size)
            edge = band.end
        }
    }

    return minOf(limit + (rows.size * MARGIN).toInt(), paddedEdge(rows, edge, margin))
}

private fun paddedEdge(rows: IntArray, edge: Int, margin: Float): Int {
    if (edge == 0) return 0

    val fringe = (edge + 1..minOf(edge + FRINGE, rows.lastIndex)).takeWhile { rows[it] >= FRINGE_STROKES }

    return (edge + fringe.size + margin * rows.size).toInt()
}

private fun titleBands(rows: IntArray, limit: Int): List<TitleBand> {
    val bands = mutableListOf<TitleBand>()
    var position = 0

    while (position < limit) {
        if (rows[position] >= STROKES) {
            val band = titleBand(rows, position)

            bands.add(band)
            position = band.end
        }

        position++
    }

    return bands
}

private fun titleBand(rows: IntArray, start: Int): TitleBand {
    val band = TitleBand(start)
    var index = start

    while (index < rows.size && index - band.end <= ROW_GAP) {
        if (rows[index] >= STROKES) band.include(index, rows[index])

        index++
    }

    return band
}
