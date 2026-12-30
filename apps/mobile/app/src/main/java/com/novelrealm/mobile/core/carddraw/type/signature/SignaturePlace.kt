package com.novelrealm.mobile.core.carddraw.type.signature

import com.novelrealm.mobile.core.carddraw.composition.layout.CLEARANCE
import com.novelrealm.mobile.core.carddraw.composition.layout.SEAL_HEIGHT
import com.novelrealm.mobile.core.carddraw.decor.SEAL_SIZE
import com.novelrealm.mobile.core.carddraw.ground.GroundLayer
import com.novelrealm.mobile.core.carddraw.press.CardBox
import com.novelrealm.mobile.core.carddraw.press.CardPress.WIDTH
import com.novelrealm.mobile.core.data.card.recipe.CardAlign
import com.novelrealm.mobile.core.data.card.recipe.CardSignature

private const val UNDER_WINDOW = 168f
private const val UNDER_TEXT = 108f
private const val STRIP_START = 96f
private const val SEAL_GAP = 128f
private const val TARGET_HEIGHT = 96f
private const val TARGET_WIDTH = 480f
private const val TARGET_ASCENT = 36f
private const val END_HEIGHT = 50f
private const val WINDOW_DEPTH = 90f
private const val TARGET_DESCENT = TARGET_HEIGHT - TARGET_ASCENT

internal class SignaturePlace(val layer: GroundLayer, byline: Byline) {
    val room = layer.room
    private val text = layer.text
    private val job = room.job
    private val moves = job.recipe.moved
    val strip = job.strips && room.ground.full
    val sealed = job.signature == CardSignature.SEAL
    private val below = job.signature == CardSignature.UNDER
    private val book = layer.book
    private val align = alignment()
    private val column = (book?.left ?: (WIDTH - room.margin)) - room.margin
    private val available = when {
        sealed && book == null -> column - SEAL_HEIGHT
        book != null -> column - CLEARANCE
        else -> room.column
    }

    val label = byline.fit(available, room.ends || strip, strip)
    private val width = when {
        strip -> label.stripWidth
        room.ends -> room.column
        else -> label.width
    }

    val x = left()
    val y = baseline()
    val box = target()

    private fun alignment() = when {
        job.signature == CardSignature.CENTER && book == null -> CardAlign.CENTER
        below && room.look.align == CardAlign.CENTER -> CardAlign.CENTER
        below && room.look.align == CardAlign.RIGHT -> CardAlign.RIGHT
        else -> CardAlign.LEFT
    }

    private fun left(): Float {
        val anchor = when {
            room.ends -> room.margin
            align == CardAlign.CENTER -> (WIDTH - width) / 2
            align == CardAlign.RIGHT -> room.left + room.width - width
            book != null -> room.margin
            below -> text.left
            job.strips -> STRIP_START
            else -> room.margin
        }

        val right = minOf(WIDTH - room.edge, room.margin + available + if (book != null || sealed) 0f else room.margin)

        return (anchor + moves.creditX).coerceIn(room.edge, maxOf(room.edge, right - width))
    }

    private fun home(): Float = when {
        !below -> room.creditBaseline(text.cut)
        room.look.decor.window -> text.end + UNDER_WINDOW
        else -> text.end + UNDER_TEXT
    }

    private fun baseline(): Float {
        val window = room.look.decor.window
        val low = room.edge + TARGET_ASCENT
        val high = room.height - room.edge - if (room.ends) END_HEIGHT - TARGET_ASCENT else TARGET_DESCENT
        val panel = if (window) WINDOW_DEPTH else 0f
        val end = text.bounds.bottom + panel + TARGET_ASCENT + CLEARANCE
        val before = text.top - panel - TARGET_DESCENT - CLEARANCE
        val requested = (home() + moves.creditY).coerceIn(low, high)

        return if (!sealed && requested <= before) requested else maxOf(requested, end).coerceAtMost(high)
    }

    fun start(advance: Float) = when (align) {
        CardAlign.CENTER -> x + (width - advance) / 2
        CardAlign.RIGHT -> x + width - advance
        else -> x
    }

    private fun target(): CardBox {
        val span = if (room.ends) room.column else TARGET_WIDTH
        val height = if (room.ends) END_HEIGHT else TARGET_HEIGHT
        val left = start(span).coerceIn(0f, WIDTH - span)
        val top = y - TARGET_ASCENT

        return CardBox(left, top, left + span, top + height)
    }

    private val sealLeft: Float get() = WIDTH - room.margin - SEAL_SIZE
    private val sealTop: Float get() = (room.foot - SEAL_GAP + y - room.creditBaseline(text.cut))
        .coerceIn(text.bounds.bottom, maxOf(text.bounds.bottom, room.height - SEAL_SIZE))

    val seal: CardBox get() = CardBox(sealLeft, sealTop, sealLeft + SEAL_SIZE, sealTop + SEAL_SIZE)

    /** The seal can lie on the picture of a card whose words stand on paper. */
    val sealPictured: Boolean get() = room.ground.pictured && seal.meets(layer.area)
}
