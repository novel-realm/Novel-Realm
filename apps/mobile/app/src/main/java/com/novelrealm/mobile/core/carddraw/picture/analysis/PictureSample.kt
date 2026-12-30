package com.novelrealm.mobile.core.carddraw.picture.analysis

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import androidx.core.graphics.createBitmap
import com.novelrealm.mobile.core.carddraw.press.CardBox
import com.novelrealm.mobile.core.carddraw.press.CardContrast.CHANNEL
import com.novelrealm.mobile.core.carddraw.press.CardContrast.GREEN
import com.novelrealm.mobile.core.carddraw.press.CardContrast.RED
import kotlin.math.roundToInt

private const val LONG_EDGE = 384
private const val RED_WEIGHT = 0.30f
private const val GREEN_WEIGHT = 0.59f
private const val BLUE_WEIGHT = 0.11f

internal class PictureSample(val width: Int, val height: Int, val pixels: IntArray) {
    fun brightness(): FloatArray = FloatArray(pixels.size, ::brightness)

    fun brightness(index: Int): Float {
        val color = pixels[index]

        return (color shr RED and CHANNEL) * RED_WEIGHT + (color shr GREEN and CHANNEL) * GREEN_WEIGHT +
            (color and CHANNEL) * BLUE_WEIGHT
    }
}

internal fun Bitmap.sample(): PictureSample {
    val scale = minOf(1f, LONG_EDGE.toFloat() / maxOf(width, height))
    val columns = (scale * width).roundToInt().coerceAtLeast(1)
    val rows = (scale * height).roundToInt().coerceAtLeast(1)

    return sample(CardBox(0f, 0f, width.toFloat(), height.toFloat()), columns, rows)
}

internal fun Bitmap.sample(crop: CardBox, columns: Int, rows: Int): PictureSample {
    val source = RectF(crop.left, crop.top, crop.right, crop.bottom)
    val target = RectF(0f, 0f, columns.toFloat(), rows.toFloat())
    val matrix = Matrix().apply { setRectToRect(source, target, Matrix.ScaleToFit.FILL) }
    val thumbnail = createBitmap(columns, rows)
    val pixels = IntArray(columns * rows)

    Canvas(thumbnail).drawBitmap(this, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
    thumbnail.getPixels(pixels, 0, columns, 0, 0, columns, rows)
    thumbnail.recycle()

    return PictureSample(columns, rows, pixels)
}
