package com.novelrealm.mobile.core.carddraw.stroke

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.core.graphics.createBitmap
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.carddraw.press.CardContrast.brushInk
import com.novelrealm.mobile.core.carddraw.press.CardContrast.inkOnMarker
import com.novelrealm.mobile.core.carddraw.press.CardFonts
import com.novelrealm.mobile.core.carddraw.press.TypedLine
import com.novelrealm.mobile.core.carddraw.press.TypedRun
import com.novelrealm.mobile.core.carddraw.press.TypedText
import com.novelrealm.mobile.core.data.card.recipe.CardPen
import com.novelrealm.mobile.core.data.card.recipe.CardVoice

private const val PIXEL_RATIO = 3
private const val UNIT = 2.1f
private const val WIDTH = 92
private const val HEIGHT = 62
private const val ROMAN_WEIGHT = 440
private const val TYPE_SIZE = 62f
private const val STROKE_SPACE = 56f
private const val BASELINE = HEIGHT * UNIT / 2 + 17
private const val TILE_SEED = 3
private const val HALF_ALPHA = 128
private const val ERASE_INSET = 6f
private const val ERASE_OFFSET = 15f
private const val ERASE_WIDTH = 4f

internal fun tileScale(wordWidth: Float): Float = minOf(1f, WIDTH * UNIT / (wordWidth + STROKE_SPACE))

class PenTiles(context: Context, private val fonts: CardFonts, private val ink: Int) {
    private val word = context.getString(R.string.forge_pen_sample)

    fun penTile(pen: CardPen?, marker: Int, line: Int): Bitmap {
        val tile = createBitmap(WIDTH * PIXEL_RATIO, HEIGHT * PIXEL_RATIO)
        val canvas = Canvas(tile)
        canvas.scale(PIXEL_RATIO / UNIT, PIXEL_RATIO / UNIT)

        val paint = fill(ink).apply {
            typeface = fonts.face(CardVoice.ROMAN, ROMAN_WEIGHT, false)
            textSize = TYPE_SIZE
            isSubpixelText = true
            hinting = Paint.HINTING_OFF
        }

        val width = paint.measureText(word)
        val scale = tileScale(width)
        canvas.scale(scale, scale, WIDTH * UNIT / 2, HEIGHT * UNIT / 2)

        val x = (WIDTH * UNIT - width) / 2
        val run = TypedRun(x, x + width)
        val text = TypedText(28f, 80f, listOf(TypedLine(BASELINE, run.x1, listOf(run))))

        when (pen) {
            CardPen.MARKER -> paint.color = canvas.highlight(run, marker)
            CardPen.PEN -> pen(canvas, text, line, TILE_SEED)
            CardPen.CIRCLE -> circle(canvas, text, line, TILE_SEED)
            CardPen.BRUSH -> {
                brush(canvas, text, line, TILE_SEED)
                paint.color = brushInk(line)
            }
            CardPen.COLOR -> paint.color = line
            CardPen.MARKER_AND_PEN -> {
                paint.color = canvas.highlight(run, marker)
                penUnderMarker(canvas, text, line, TILE_SEED)
            }
            null -> paint.alpha = HALF_ALPHA
        }

        canvas.drawText(word, x, BASELINE, paint)

        if (pen == null) {
            val top = BASELINE - ERASE_OFFSET
            canvas.drawRect(x - ERASE_INSET, top, run.x1 + ERASE_INSET, top + ERASE_WIDTH, paint)
        }

        return tile
    }

    private fun Canvas.highlight(run: TypedRun, marker: Int): Int {
        val start = run.x0.toDouble()
        val end = run.x1.toDouble()
        val y = BASELINE.toDouble()
        val band = listOf(InkPoint(start - 6, y - 43), InkPoint(end + 10, y - 46),
            InkPoint(end + 7, y + 11), InkPoint(start - 9, y + 13))

        drawPath(polygon(band), fill(marker))

        return inkOnMarker(marker, Color.WHITE)
    }
}
