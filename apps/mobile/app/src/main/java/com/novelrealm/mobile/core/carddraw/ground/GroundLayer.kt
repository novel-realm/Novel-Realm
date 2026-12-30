package com.novelrealm.mobile.core.carddraw.ground

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Shader
import com.novelrealm.mobile.core.carddraw.composition.layout.CardRoom
import com.novelrealm.mobile.core.carddraw.composition.layout.PRINT_INSET
import com.novelrealm.mobile.core.carddraw.frame.PrintColors
import com.novelrealm.mobile.core.carddraw.frame.etching
import com.novelrealm.mobile.core.carddraw.frame.mount
import com.novelrealm.mobile.core.carddraw.matter.FULL_GRAIN
import com.novelrealm.mobile.core.carddraw.matter.grain
import com.novelrealm.mobile.core.carddraw.press.CardBox
import com.novelrealm.mobile.core.carddraw.press.CardPress.WIDTH
import com.novelrealm.mobile.core.carddraw.stroke.fade
import com.novelrealm.mobile.core.carddraw.stroke.fill
import com.novelrealm.mobile.core.carddraw.type.setting.Lettering
import com.novelrealm.mobile.core.data.card.recipe.CardFrame
import com.novelrealm.mobile.core.data.card.recipe.CardGround
import com.novelrealm.mobile.core.data.card.recipe.CardPlace

private const val FRAME_Y = .4f
private const val PLATE = 62f
private const val FADE_EXTENSION = 90f
private const val FADE_END = 60f
private const val BOOK_TAIL = 80f
private const val PAGE_GAP = 40f
private const val COVER_RATIO = 1.4f
private const val MAXIMUM_RATIO = 1.5f
private const val COVER_WIDTH = 520f
private const val FRAMED_WIDTH = 310f
private const val MIN_WIDTH = 300f
private const val FRAMED_MINIMUM = 160f
private const val BOOK_FILL = .86f
private const val BOOK_SPINE = 26f
private const val SHADOW = 0x6B14121E
private const val SHADOW_RADIUS = 60f
private const val SHADOW_OFFSET = 22f

internal class GroundLayer(val room: CardRoom, val text: Lettering) {
    private val job = room.job
    val tone = GroundTone(room.look, job.pictures.colors(room.ground))
    private val picture = CardPhoto(room, tone)
    private val height = room.height
    private val cut = text.cut
    private val lift = if (room.look.frame == CardFrame.MOUNT) 0f else room.safe * FRAME_Y

    /** The line of a frame. A story keeps it clear of the controls that cover its two ends. */
    val frame = (if (room.look.frame == CardFrame.ENGRAVED) PLATE else PRINT_INSET).let {
        CardBox(it, it + lift, WIDTH - it, height - it - lift)
    }

    val book = if (room.ground == CardGround.BOOK) coverBox() else null
    val area = when (room.ground) {
        CardGround.ETCHING -> CardBox(PRINT_INSET, PRINT_INSET, WIDTH - PRINT_INSET, PRINT_INSET + cut)
        CardGround.FADE -> CardBox(0f, 0f, WIDTH, cut + FADE_EXTENSION)
        CardGround.HALF -> if (room.place == CardPlace.BOTTOM) {
            CardBox(0f, 0f, WIDTH, height - cut)
        } else {
            CardBox(0f, cut, WIDTH, height)
        }
        else -> book ?: CardBox(room.inset, room.inset, WIDTH - room.inset, height - room.inset)
    }

    fun draw(canvas: Canvas) {
        canvas.drawColor(tone.color)

        when (room.ground) {
            CardGround.PLAIN -> Unit
            CardGround.GLOW -> FlatGround(tone, height).glow(canvas)
            CardGround.HORIZON -> FlatGround(tone, height).horizon(canvas)
            CardGround.HALF -> picture.draw(canvas, area)
            CardGround.ETCHING -> etching(canvas, area, PrintColors(tone.color, tone.engraving)) {
                picture.draw(canvas, area)
            }
            CardGround.BOOK -> book(canvas)
            CardGround.FADE -> fadePicture(canvas)
            CardGround.COVER, CardGround.MONOCHROME -> whole(canvas)
        }
    }

    private fun whole(canvas: Canvas) {
        if (room.mount) {
            mount(canvas, area, tone.mount) { picture.draw(canvas, area) }
        } else {
            picture.draw(canvas, area)
        }

        if (room.ground == CardGround.MONOCHROME) grain(canvas, FULL_GRAIN)
    }

    private fun fadePicture(canvas: Canvas) {
        picture.draw(canvas, area)

        val stages = doubleArrayOf(0.0, .16, .58, .92, 1.0)
        val colors = IntArray(stages.size) { fade(tone.color, stages[it]) }
        val stops = floatArrayOf(0f, .3f, .6f, .85f, 1f)
        val gradient = LinearGradient(0f, cut / 2, 0f, cut + FADE_END, colors, stops, Shader.TileMode.CLAMP)

        canvas.drawRect(0f, cut / 2, WIDTH, height, fill(tone.color).apply { shader = gradient })
    }

    private fun coverBox(): CardBox {
        val source = job.pictures.bitmap
        val ratio = source?.let { it.height.toFloat() / it.width } ?: COVER_RATIO
        val space = height - text.end - BOOK_TAIL - room.padding - if (job.page) PAGE_GAP else 0f
        val framed = room.look.frame != CardFrame.NONE
        val max = if (framed) FRAMED_WIDTH else COVER_WIDTH
        val low = if (framed) room.margin - BOOK_SPINE + lift else 0f
        val preferred = (space * BOOK_FILL / minOf(ratio, COVER_RATIO)).coerceIn(MIN_WIDTH, max)
        val inside = (space - low) / minOf(ratio, MAXIMUM_RATIO)
        val width = if (framed) minOf(preferred, maxOf(inside, FRAMED_MINIMUM)) else preferred
        val bookHeight = width * minOf(ratio, MAXIMUM_RATIO)
        val right = WIDTH - room.margin
        val top = height - low - minOf(bookHeight, space - low)

        return CardBox(right - width, top, right, top + bookHeight)
    }

    private fun book(canvas: Canvas) {
        grain(canvas, FULL_GRAIN)

        val scale = canvas.width / WIDTH
        val shadow = fill(Color.BLACK).apply {
            setShadowLayer(SHADOW_RADIUS * scale, 0f, SHADOW_OFFSET * scale, SHADOW)
        }

        canvas.drawRect(area.rect(), shadow)
        picture.draw(canvas, area)
    }
}
