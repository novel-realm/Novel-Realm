package com.novelrealm.mobile.core.carddraw.type.lines

internal const val INITIAL_ROWS = 3
private const val BALANCE_STEPS = 11
private const val FULL_HEIGHT_THRESHOLD = 56f
private const val RESIZE_FLOOR = 24f
private const val DENSE_SPACE = .1f
private const val PARAGRAPH_SPACE = .28f
internal const val SIZE_STEP = 2f

internal class LineBreaker(private val words: List<MeasuredWord>, private val metrics: TypeMetrics) {
    private val paragraphSpace = if (metrics.dense) DENSE_SPACE else PARAGRAPH_SPACE

    fun fit(width: Float, height: Float, fraction: Float, scale: Float): TextBlock {
        val preferred = measure(width, height * fraction, metrics.maximum)
        val fitted = if (preferred.size < FULL_HEIGHT_THRESHOLD) measure(width, height) else preferred

        return resize(width, height, fitted, scale)
    }

    fun resize(width: Float, height: Float, fitted: TextBlock, scale: Float): TextBlock {
        if (scale == 1f) return fitted

        return measure(width, height, maxOf(RESIZE_FLOOR, fitted.size * scale))
    }

    fun measure(width: Float, height: Float, maximum: Float = metrics.maximum): TextBlock {
        var size = maximum

        while (size > SIZE_STEP) {
            val rows = flow(width, size)

            if (fits(rows, width, height)) return balance(rows, width, size)

            size -= SIZE_STEP
        }

        return smallest(width, height)
    }

    private fun smallest(width: Float, height: Float): TextBlock {
        var lower = 0f
        var upper = SIZE_STEP

        repeat(BALANCE_STEPS) {
            val size = (lower + upper) / 2

            if (fits(flow(width, size), width, height)) lower = size else upper = size
        }

        return TextBlock(flow(width, lower), lower)
    }

    private fun fits(rows: List<Row>, width: Float, height: Float): Boolean =
        (rows.lastOrNull()?.baseline ?: 0f) <= height && rows.all { it.width + it.indent <= width }

    private fun balance(rows: List<Row>, width: Float, size: Float): TextBlock {
        if (metrics.initial != null) return TextBlock(rows, size)

        var lower = width / 2
        var upper = width
        var best = rows

        repeat(BALANCE_STEPS) {
            val middle = (lower + upper) / 2
            val trial = flow(middle, size)

            if (trial.size > rows.size || trial.any { row -> row.width > middle }) {
                lower = middle
            } else {
                best = trial
                upper = middle
            }
        }

        return TextBlock(best, size)
    }

    fun flow(width: Float, size: Float): List<Row> {
        val rows = mutableListOf<Row>()
        var start = 0
        var y = metrics.cap * size

        while (start < words.size) {
            val inset = if (rows.size < INITIAL_ROWS) metrics.indent * size else 0f
            val row = nextRow(start, width - inset, size)

            if (start > 0 && words[start].token.paragraph) y += paragraphSpace * size

            rows += row.copy(baseline = y, indent = inset)
            start = row.end
            y += metrics.leading * size
        }

        return rows
    }

    private fun nextRow(start: Int, room: Float, size: Float): Row {
        var width = words[start].width * size
        var end = start + 1

        while (end < words.size) {
            val word = words[end]
            val next = width + (word.gap + word.width) * size

            if (word.token.paragraph || next > room) break

            width = next
            end++
        }

        return Row(start, end, width, 0f, size)
    }
}
