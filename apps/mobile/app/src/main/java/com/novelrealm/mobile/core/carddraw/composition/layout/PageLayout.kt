package com.novelrealm.mobile.core.carddraw.composition.layout

import com.novelrealm.mobile.core.carddraw.press.CardBox
import com.novelrealm.mobile.core.carddraw.press.CardPress.WIDTH
import com.novelrealm.mobile.core.carddraw.type.lines.LineBreaker
import com.novelrealm.mobile.core.carddraw.type.lines.MeasuredWord
import com.novelrealm.mobile.core.carddraw.type.lines.Row
import com.novelrealm.mobile.core.carddraw.type.lines.SIZE_STEP
import com.novelrealm.mobile.core.carddraw.type.setting.BOX_DESCENT
import com.novelrealm.mobile.core.carddraw.type.setting.BodyMeasure
import com.novelrealm.mobile.core.carddraw.type.setting.Haze
import com.novelrealm.mobile.core.carddraw.type.setting.Lettering
import com.novelrealm.mobile.core.carddraw.type.setting.SetLine
import com.novelrealm.mobile.core.carddraw.type.setting.position
import com.novelrealm.mobile.core.data.card.recipe.CardGround
import com.novelrealm.mobile.core.data.card.recipe.CardPlace

private const val HALF_CUT = .54f
private const val ETCHING_CUT = .42f
private const val FADE_CUT = .4f
private const val MAXIMUM_CUT = .56f
private const val STORY_SHIFT = .4f
private const val ETCHING_GAP = 12f
private const val FADE_OVERLAP = 10f
private const val SIGNATURE_ROOM = 50f
private const val PAGE_CAP = 84f
private const val TILE_CAP = 104f
private const val SPLIT_CAP = 76f
private const val SPLIT_TILE_CAP = 96f
private const val CONTEXT_FRACTION = .45f
private const val BOOK_FRACTION = .26f
private const val SPLIT_FRACTION = .42f
private const val TEXT_FRACTION = .8f
private const val LONG_LEADING = 1.24f
private const val LINE_SPACING = 1.4f
private const val BOOK_CENTER = .3f
private const val SPLIT_SHIFT = 14f
private const val FOOTER = 230f
private const val TOP_OVERFLOW = 40f
private const val END_OVERFLOW = 60f
private const val LOWER_FADE = 170f
private const val LOWER_START = 110f
private const val SPLIT_START = 8f
private const val SPLIT_FADE = 90f
private const val UPPER_OFFSET = .55f
private const val UPPER_FADE = 1.3f

internal class PageLayout(private val room: CardRoom, private val body: BodyMeasure) {
    private val job = room.job
    private val height = room.height
    private val long = body.passage.long
    private val metrics = body.metrics.copy(leading = if (long) LONG_LEADING else LINE_SPACING)
    private val book = room.ground == CardGround.BOOK
    private val inset = room.split && !book
    private val cut = pictureHeight()
    private val lowerHalf = room.ground == CardGround.HALF && room.place == CardPlace.BOTTOM
    private val start = when (room.ground) {
        CardGround.HALF -> if (lowerHalf) height - cut else 0f
        CardGround.ETCHING -> PRINT_INSET + cut + ETCHING_GAP
        CardGround.FADE -> cut - FADE_OVERLAP
        else -> 0f
    }

    private val end = if (room.ground == CardGround.HALF && !lowerHalf) cut else height
    private val signed = room.credit > 0f
    private val limit = if (signed) room.creditBaseline(cut) - SIGNATURE_ROOM else end
    private val space = (limit - start).coerceAtLeast(1f)
    private val dx = job.recipe.moved.textX.toFloat().coerceIn(room.edge - room.margin, room.margin - room.edge)

    private fun pictureHeight(): Float {
        val split = room.look.split?.takeIf { it > 0f }

        return when (room.ground) {
            CardGround.HALF -> height * (split ?: HALF_CUT) + room.safe * STORY_SHIFT
            CardGround.ETCHING -> height * minOf(MAXIMUM_CUT, split ?: ETCHING_CUT)
            CardGround.FADE -> height * minOf(MAXIMUM_CUT, split ?: FADE_CUT)
            else -> 0f
        }
    }

    private fun preferredSize(): Float {
        val cap = when {
            inset -> if (job.tile) SPLIT_TILE_CAP else SPLIT_CAP
            job.tile -> TILE_CAP
            else -> PAGE_CAP
        }

        val available = when {
            long && !room.split -> minOf(space * TEXT_FRACTION, room.bottom - room.top)
            long -> space * TEXT_FRACTION
            inset -> space * SPLIT_FRACTION
            book -> (room.bottom - room.top) * BOOK_FRACTION
            else -> (room.bottom - room.top) * CONTEXT_FRACTION
        }

        val breaker = LineBreaker(body.words, if (long) metrics else body.metrics)
        val fitted = breaker.measure(room.column, available, cap)

        return breaker.resize(room.column, space * TEXT_FRACTION, fitted, room.look.size).size
    }

    private fun pageWords(): List<MeasuredWord> {
        val context = job.subject
        val before = body.context(context.before.takeLast(CONTEXT_LIMIT), before = true)
        val after = body.context(context.after.take(CONTEXT_LIMIT), before = false)

        return before + body.words.joined() + after.joined()
    }

    fun arrange(): Lettering {
        val words = pageWords()
        val breaker = LineBreaker(words, metrics)
        var size = preferredSize()
        var rows = breaker.flow(room.column, size)
        var active = visibleRows(words, rows)

        while (active.height > space - size && size > 1f) {
            size = maxOf(1f, size - SIZE_STEP)
            rows = breaker.flow(room.column, size)
            active = visibleRows(words, rows)
        }

        return layout(words, rows, active, top(words, rows[active.start], active.height))
    }

    private fun top(words: List<MeasuredWord>, first: Row, tall: Float): Float {
        val quote = words.subList(first.start, first.end).filter { !it.token.context }
        val rise = (quote.maxOf { body.ascent(it.token.text) } - metrics.cap).coerceAtLeast(0f) * first.size
        val natural = maxOf(start, midpoint() - tall / 2)
        val low = minOf(natural, (if (start > 0f) start else room.edge) + rise)
        val high = minOf(limit - first.size * UPPER_OFFSET, height - room.edge - first.size * BOX_DESCENT) - tall

        return (midpoint() - tall / 2 + job.recipe.moved.textY).coerceIn(low, maxOf(low, high))
    }

    private fun visibleRows(words: List<MeasuredWord>, rows: List<Row>): Excerpt {
        fun containsQuote(row: Row) = (row.start until row.end).any { !words[it].token.context }

        val first = rows.indexOfFirst(::containsQuote)
        val last = rows.indexOfLast(::containsQuote)
        val top = rows[first].baseline - rows[first].size * body.metrics.cap

        return Excerpt(first, last, top, rows[last].baseline - top)
    }

    private fun midpoint(): Float = when {
        book -> (height + room.safe) * BOOK_CENTER
        inset -> (start + limit) / 2 + if (start > 0f) SPLIT_SHIFT else 0f
        else -> (room.top + if (signed) height - FOOTER else room.bottom) / 2
    }

    private fun layout(words: List<MeasuredWord>, rows: List<Row>, active: Excerpt, top: Float): Lettering {
        val lines = mutableListOf<SetLine>()
        val haze = mutableListOf<Haze>()

        rows.forEachIndexed { index, row ->
            val y = top + row.baseline - active.offset

            if (y in start - TOP_OVERFLOW..end + END_OVERFLOW) {
                val (behind, quote) = row.position(words, room.margin + dx).partition { it.token.context }
                val leading = row.size * metrics.leading
                val distance = maxOf(active.start - index, index - active.end, 0)

                if (quote.isNotEmpty()) lines += SetLine(y, row.size, leading, quote)

                if (behind.isNotEmpty()) {
                    haze += Haze(SetLine(y, row.size, leading, behind), distance, opacity(y, row.size))
                }
            }
        }

        val region = CardBox(room.mat, maxOf(start, room.mat), WIDTH - room.mat, minOf(end, height - room.mat))

        return Lettering(lines, top, rows.first().size, cut, dx, haze, region)
    }

    private fun opacity(y: Float, size: Float): Float {
        val tail = if (room.split) {
            (limit + SPLIT_START - y) / SPLIT_FADE
        } else {
            (room.foot - LOWER_START - y) / LOWER_FADE
        }

        val head = (y - start - size * UPPER_OFFSET) / (size * UPPER_FADE)

        return (if (signed) tail.coerceIn(0f, 1f) else 1f) * (if (start > 0f) head.coerceIn(0f, 1f) else 1f)
    }

    private data class Excerpt(val start: Int, val end: Int, val offset: Float, val height: Float)
}

private const val CONTEXT_LIMIT = 500

private fun List<MeasuredWord>.joined(): List<MeasuredWord> = mapIndexed { index, word ->
    if (index == 0) word.copy(token = word.token.copy(spaced = true)) else word
}
