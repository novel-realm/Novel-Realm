package com.novelrealm.mobile.core.carddraw.type.lines

import kotlin.math.ceil
import kotlin.math.min

private const val SEARCH_LIMIT = 16
private const val MINIMUM_SIZE = 60f
private const val GAP = 24f
private const val SIZE_RATIO = 2.6f
private const val SIZE_PENALTY = 300f
private const val TARGET_LINES = 9f
private const val ACCENT_HEIGHT = 1.3f
private const val STACKED_HEIGHT = 1.46f
private const val LOW_CASE_HEIGHT = 1.2f
private const val PUNCTUATION_HEIGHT = 1.12f
private const val CAP_HEIGHT = 1.02f
private const val PUNCTUATION_LOOKBACK = 4

internal class Poster(
    private val words: List<MeasuredWord>,
    private val metrics: TypeMetrics,
    private val capitals: Boolean,
) {
    private val marks = words.map { LetterMarks(it.token.text) }

    fun fit(width: Float, height: Float, scale: Float): TextBlock {
        val rows = when {
            words.any { it.token.paragraph } -> null
            words.size <= SEARCH_LIMIT -> Search(width, height).best ?: groups(width, height)
            else -> groups(width, height)
        }

        if (rows == null) return LineBreaker(words, metrics).fit(width, height, 1f, scale)

        return TextBlock(resize(rows, min(1f, scale)), 0f)
    }

    private fun resize(rows: List<Row>, scale: Float): List<Row> = rows.mapIndexed { index, row ->
        val space = index * GAP

        row.copy(size = row.size * scale, width = row.width * scale, baseline = (row.baseline - space) * scale + space)
    }

    private fun groups(width: Float, height: Float): List<Row>? {
        val target = maxOf(2, ceil(words.size / TARGET_LINES).toInt())

        for (count in target..words.size) {
            val rows = equalRows(count, width)

            if (rows.last().baseline <= height && rows.all { it.size.isFinite() }) return rows
        }

        return null
    }

    private fun equalRows(count: Int, width: Float): List<Row> {
        val result = mutableListOf<Row>()
        var start = 0
        var y = 0f

        while (start < words.size) {
            val next = start + count
            val end = if (words.size - next < count / 2f) words.size else next
            val row = line(start, end, width)

            y += row.baseline
            result += row.copy(baseline = y)
            start = end
            y += GAP
        }

        return result
    }

    private fun line(start: Int, end: Int, width: Float): Row {
        var advance = words[start].width

        for (i in start + 1 until end) advance += words[i].width + words[i].gap

        val size = width / advance

        return Row(start, end, width, size * rise(start, end) * metrics.cap, size)
    }

    private fun rise(start: Int, end: Int): Float = when {
        !capitals -> LOW_CASE_HEIGHT
        start == 0 -> CAP_HEIGHT
        (start until end).any { marks[it].above > 1 } -> STACKED_HEIGHT
        (start until end).any { marks[it].above > 0 } -> ACCENT_HEIGHT
        (maxOf(0, start - PUNCTUATION_LOOKBACK) until start).any {
            marks[it].below || words[it].token.text.lastOrNull() in listOf(',', ';')
        } -> PUNCTUATION_HEIGHT
        else -> CAP_HEIGHT
    }

    /** A short poster can try every line break. Reward height, but avoid a single disproportionately large line. */
    private inner class Search(width: Float, val height: Float) {
        private val choices = List(words.size) { start ->
            (start + 1..words.size).map { line(start, it, width) }
                .takeWhile { it.size >= MINIMUM_SIZE || it.end == start + 1 }
        }

        private val path = mutableListOf<Row>()
        private var score = Float.NEGATIVE_INFINITY
        var best: List<Row>? = null
            private set

        init {
            if (words.isNotEmpty()) visit(0, 0f)
        }

        private fun visit(start: Int, top: Float) {
            for (row in choices[start]) {
                val y = top + row.baseline

                if (y > height) continue

                path += row.copy(baseline = y)

                if (row.end == words.size) consider(y) else visit(row.end, y + GAP)

                path.removeAt(path.lastIndex)
            }
        }

        private fun consider(y: Float) {
            val ratio = path.maxOf { it.size } / path.minOf { it.size }
            val value = y - maxOf(0f, ratio - SIZE_RATIO) * SIZE_PENALTY

            if (value > score) {
                score = value
                best = path.toList()
            }
        }
    }
}
