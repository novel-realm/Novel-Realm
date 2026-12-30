package com.novelrealm.mobile.core.carddraw.ground

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withSave
import com.novelrealm.mobile.core.carddraw.composition.layout.CardRoom
import com.novelrealm.mobile.core.carddraw.matter.halfSize
import com.novelrealm.mobile.core.carddraw.picture.analysis.sample
import com.novelrealm.mobile.core.carddraw.press.CardBox
import com.novelrealm.mobile.core.carddraw.press.CardPress.WIDTH
import com.novelrealm.mobile.core.carddraw.stroke.fill
import com.novelrealm.mobile.core.data.card.recipe.CardGround
import com.novelrealm.mobile.core.data.card.recipe.CardPicture
import com.novelrealm.mobile.core.ui.image.blurredCopy
import kotlin.math.roundToInt

private const val MONO_WIDTH = 720
private const val BLUR_WIDTH = 216
private const val BLUR_OVERSCAN = .8f
private const val SOFTENING = 2.5f

internal class CardPhoto(private val room: CardRoom, private val tone: GroundTone) {
    private val pictures = room.job.pictures
    private val filter = Paint(Paint.FILTER_BITMAP_FLAG)
    private val blur = if (room.ground == CardGround.COVER) room.look.blur else 0

    fun draw(canvas: Canvas, area: CardBox) {
        if (area.width <= 0 || area.height <= 0) return

        val source = pictures.bitmap

        when {
            source == null -> canvas.drawRect(area.rect(), fill(tone.palette.mid))
            blur > 0 -> blurred(canvas, source, area)
            room.job.tile && source.width > 2 * canvas.width -> {
                val smaller = source.halfSize()

                try {
                    picture(canvas, smaller, area)
                } finally {
                    smaller.recycle()
                }
            }
            else -> picture(canvas, source, area)
        }
    }

    private fun picture(canvas: Canvas, source: Bitmap, area: CardBox) {
        val zone = area.rect()
        val crop = crop(area, source)

        if (room.ground == CardGround.MONOCHROME) {
            mono(canvas, source, crop, zone)
        } else {
            canvas.photo(source, crop, zone)
        }
    }

    private fun crop(area: CardBox, source: Bitmap): CardBox {
        val input = if (source === pictures.bitmap) pictures else pictures.copy(bitmap = source)

        if (room.ground != CardGround.BOOK) return input.crop(room.job.recipe.picture, area.width, area.height)

        val whole = input.copy(bare = CardBox(0f, 0f, 1f, 1f), panX = 50, panY = 50)

        return whole.crop(CardPicture(), area.width, area.height)
    }

    private fun Canvas.photo(bitmap: Bitmap, source: CardBox, target: RectF) {
        val matrix = Matrix().apply { setRectToRect(source.rect(), target, Matrix.ScaleToFit.FILL) }

        withSave {
            clipRect(target)
            drawBitmap(bitmap, matrix, filter)
        }
    }

    private fun mono(canvas: Canvas, bitmap: Bitmap, crop: CardBox, zone: RectF) {
        val columns = minOf(canvas.width, MONO_WIDTH)
        val rows = (columns * zone.height() / zone.width()).roundToInt()
        val sample = bitmap.sample(crop, columns, rows)

        Monochrome(tone).tint(sample)

        val image = Bitmap.createBitmap(sample.pixels, columns, rows, Bitmap.Config.ARGB_8888)
        canvas.drawBitmap(image, null, zone, filter)
        image.recycle()
    }

    private fun blurred(canvas: Canvas, bitmap: Bitmap, area: CardBox) {
        val zone = area.rect().apply { inset(-blur * BLUR_OVERSCAN, -blur * BLUR_OVERSCAN) }
        val crop = pictures.crop(room.job.recipe.picture, zone.width(), zone.height())
        val columns = minOf(canvas.width, BLUR_WIDTH, (WIDTH * SOFTENING / blur).roundToInt()).coerceAtLeast(1)
        val rows = (columns * zone.height() / zone.width()).roundToInt().coerceAtLeast(1)
        var image = createBitmap(columns, rows)

        Canvas(image).photo(bitmap, crop, RectF(0f, 0f, columns.toFloat(), rows.toFloat()))

        repeat(2) {
            val next = image.blurredCopy()
            image.recycle()
            image = next
        }

        canvas.drawBitmap(image, null, zone, filter)
        image.recycle()
    }
}

internal fun CardBox.rect() = RectF(left, top, right, bottom)
