package com.novelrealm.mobile.core.carddraw.composition.layout

import com.novelrealm.mobile.core.carddraw.press.CardBox
import com.novelrealm.mobile.core.carddraw.press.CardPress.WIDTH
import com.novelrealm.mobile.core.carddraw.type.lines.INITIAL_ROWS
import com.novelrealm.mobile.core.carddraw.type.lines.LineBreaker
import com.novelrealm.mobile.core.carddraw.type.lines.Poster
import com.novelrealm.mobile.core.carddraw.type.lines.Row
import com.novelrealm.mobile.core.carddraw.type.lines.TextBlock
import com.novelrealm.mobile.core.carddraw.type.setting.BOX_DESCENT
import com.novelrealm.mobile.core.carddraw.type.setting.BodyMeasure
import com.novelrealm.mobile.core.carddraw.type.setting.Lettering
import com.novelrealm.mobile.core.carddraw.type.setting.SetLine
import com.novelrealm.mobile.core.carddraw.type.setting.position
import com.novelrealm.mobile.core.data.card.recipe.CardAlign
import com.novelrealm.mobile.core.data.card.recipe.CardDecor
import com.novelrealm.mobile.core.data.card.recipe.CardGround
import com.novelrealm.mobile.core.data.card.recipe.CardPlace
import com.novelrealm.mobile.core.data.card.recipe.CardStyle
import com.novelrealm.mobile.core.data.card.recipe.hushed

private const val LONG_SILENCE = .9f
private const val HALF_RATIO = .56f
private const val HALF_MIN = .34f
private const val HALF_WINDOW = .6f
private const val HALF_TAIL = 64f
private const val HALF_TILE_TAIL = 70f
private const val LOWER_BAND_TOP = 76f
private const val PRINT_RATIO = .42f
private const val PRINT_FRACTION = .6f
private const val PRINT_LIMIT = .72f
private const val PRINT_ENDS = 176f
private const val PRINT_CREDIT = 244f
private const val PRINT_TAIL = 80f
private const val PRINT_GAP = 54f
private const val BOOK_RATIO = .44f
private const val BOOK_FRACTION = .8f
private const val FADE_RATIO = .46f
private const val FADE_FRACTION = .75f
private const val FADE_LIMIT = .62f
private const val FADE_GAP = 30f
private const val FADE_TOP = 10f
private const val PICTURE_FRACTION = .46f
private const val OPEN_FRACTION = .62f
private const val TILE_FRACTION = .8f
private const val WINDOW_CLEARANCE = 90f
private const val WINDOW_HEIGHT = 170f
private const val MINIMUM_PICTURE = 72f

internal class BodyLayout(private val room: CardRoom, private val body: BodyMeasure) {
    private val job = room.job
    private val look = job.look
    private val height = room.height
    private val pad = room.padding
    private val split = look.split?.takeIf { it > 0f }?.coerceAtMost(1f)?.times(height)
    private val wide = look.align == CardAlign.WIDE && look.decor == CardDecor.NONE && !body.passage.long
    private val breaker = LineBreaker(body.words, body.metrics)
    private val width = room.width

    fun arrange(): Lettering = when {
        job.blank || body.words.isEmpty() -> Lettering(emptyList(), 0f, 0f, 0f, 0f)
        job.page -> PageLayout(room, body).arrange()
        room.ground == CardGround.HALF -> half()
        room.ground == CardGround.ETCHING -> print()
        room.ground == CardGround.BOOK -> book()
        room.ground == CardGround.FADE -> fade()
        else -> full()
    }

    private fun fit(space: Float, fraction: Float): TextBlock {
        val available = space.coerceAtLeast(1f)
        val hushed = body.passage.long && look.hushed
        val scale = if (hushed) look.size * LONG_SILENCE / CardStyle.SILENCE.look.size else look.size

        return if (wide) {
            Poster(body.words, body.metrics, look.capitals).fit(width, available, look.size)
        } else {
            breaker.fit(width, available, fraction, scale)
        }
    }

    private fun full(): Lettering {
        val panel = if (look.decor.window) WINDOW_HEIGHT else 0f
        val space = room.limit - room.start - room.below - panel
        val fraction = when {
            room.ground.pictured -> PICTURE_FRACTION
            job.tile -> TILE_FRACTION
            else -> OPEN_FRACTION
        }

        val block = fit(space, fraction)
        val last = room.limit - block.height - room.below
        val y = when (room.place) {
            CardPlace.TOP -> room.start
            CardPlace.BOTTOM -> last
            else -> (room.start + last) / 2 + if (room.credit > 0 && !room.ground.pictured) CLEARANCE else 0f
        }

        val top = if (look.decor.window) {
            maxOf(room.start + WINDOW_CLEARANCE, minOf(last - WINDOW_CLEARANCE, y))
        } else {
            y
        }

        return position(block, top, 0f)
    }

    private fun half(): Lettering {
        val ratio = if (job.tile) height / 2 else height * HALF_RATIO
        val fraction = when {
            look.decor.window -> HALF_WINDOW
            job.tile -> 1f
            else -> OPEN_FRACTION
        }

        val tail = if (job.tile) HALF_TILE_TAIL else HALF_TAIL
        val border = room.bandTop + 2 * pad + tail + room.below + room.pinned + room.safe
        val available = minOf(ratio - room.pinned + CLEARANCE - 2 * pad, height - border - MINIMUM_PICTURE)
        val block = fit(available, fraction)
        val minimum = split ?: (height * HALF_MIN + room.safe)
        val cut = maxOf(minimum, border + block.height).coerceAtMost(height)
        val top = if (room.place == CardPlace.BOTTOM) height - cut + LOWER_BAND_TOP else room.bandTop + room.safe

        return position(block, top + pad, cut)
    }

    private fun print(): Lettering {
        val tail = when {
            room.ends -> PRINT_ENDS
            room.credit > 0 -> PRINT_CREDIT
            else -> PRINT_TAIL
        }

        val space = height - 2 * PRINT_INSET - 2 * pad - room.below - tail - room.safe
        val block = fit(minOf(height * PRINT_RATIO - pad, space - MINIMUM_PICTURE), PRINT_FRACTION)
        val cut = minOf(height * PRINT_LIMIT, space - block.height, split ?: height)

        return position(block, PRINT_INSET + cut + PRINT_GAP + pad, cut)
    }

    private fun book(): Lettering {
        val available = room.bottom - room.top - 2 * pad - room.below
        val block = fit(minOf(height * BOOK_RATIO, available), BOOK_FRACTION)

        return position(block, room.top + pad, 0f)
    }

    private fun fade(): Lettering {
        val bottom = room.bottom - pad - room.below
        val block = fit(minOf(height * FADE_RATIO - pad, bottom - pad - CLEARANCE), FADE_FRACTION)
        val last = bottom - block.height
        val natural = minOf(height * FADE_LIMIT, last - FADE_GAP - pad)
        val cut = minOf(last - FADE_TOP, (split ?: natural) + pad).coerceAtLeast(0f)

        return position(block, minOf(cut + FADE_TOP, last), cut)
    }

    private fun position(block: TextBlock, top: Float, cut: Float): Lettering {
        val requested = job.recipe.moved
        val edge = room.edge + pad
        val left = block.rows.minOf { origin(it) - it.indent }
        val right = block.rows.maxOf { origin(it) + it.width }
        val movement = requested.textX.toFloat()
        val dx = if (look.decor.window) {
            val travel = (room.left - edge).coerceAtLeast(0f)
            movement.coerceIn(-travel, travel)
        } else {
            movement.coerceIn(minOf(0f, edge - left), maxOf(0f, WIDTH - edge - right))
        }

        val limit = if (room.ground == CardGround.HALF && room.place != CardPlace.BOTTOM) cut else room.height
        val credit = if (room.credit > 0f) room.creditBaseline(cut) - PRINT_GAP else limit - edge
        val bottom = minOf(credit - pad, limit - edge) - room.below
        val descent = block.rows.first().size * BOX_DESCENT
        val last = bottom - block.height - descent
        val high = minOf(maxOf(top, last), height - edge - block.height - descent)
        val low = room.edge + maxOf(pad, rise(block.rows.first()))
        val y = (top + requested.textY).coerceIn(minOf(top, low), maxOf(low, high))
        val lines = block.rows.map { row ->
            val words = row.position(body.words, origin(row) + dx)
            val leading = if (wide) row.size else row.size * body.metrics.leading

            SetLine(y + row.baseline, row.size, leading, words)
        }

        return Lettering(lines, y, block.size, cut, dx, initial = initial(block, left + dx, y))
    }

    /** How far the first letters stand above the top of the text, which is that of its plain capitals. */
    private fun rise(row: Row): Float {
        val letters = body.words.subList(row.start, row.end).maxOf { body.ascent(it.token.text) }
        val initial = body.metrics.initial?.let { (body.ascent(it.text) - body.metrics.cap) * it.scale } ?: 0f

        return maxOf(0f, letters * row.size - row.baseline, initial * row.size)
    }

    private fun initial(block: TextBlock, left: Float, top: Float): CardBox? {
        if (body.metrics.initial == null) return null

        val last = block.rows[minOf(INITIAL_ROWS, block.rows.size) - 1]

        return CardBox(left, top, left + block.rows.first().indent, top + last.baseline)
    }

    private fun origin(row: Row): Float = room.left + when (look.align) {
        CardAlign.CENTER -> (width - row.width) / 2
        CardAlign.RIGHT -> width - row.width
        else -> row.indent
    }
}
