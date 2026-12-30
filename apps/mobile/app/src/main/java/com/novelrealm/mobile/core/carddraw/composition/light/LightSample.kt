package com.novelrealm.mobile.core.carddraw.composition.light

import android.graphics.Canvas
import android.graphics.Color
import androidx.core.graphics.createBitmap
import com.novelrealm.mobile.core.carddraw.ground.GroundLayer
import com.novelrealm.mobile.core.carddraw.press.CardBox
import com.novelrealm.mobile.core.carddraw.press.CardContrast.CHANNEL
import com.novelrealm.mobile.core.carddraw.press.CardContrast.GREEN
import com.novelrealm.mobile.core.carddraw.press.CardContrast.RED
import com.novelrealm.mobile.core.carddraw.press.CardPress.WIDTH
import com.novelrealm.mobile.core.data.card.recipe.CardGround
import com.novelrealm.mobile.core.designsystem.tonal.luminanceOf
import kotlin.math.roundToInt

private const val COLUMNS = 108
private const val SCALE = COLUMNS / WIDTH
private const val SAMPLES = 2500
private const val TAIL = .03f
private const val QUARTER = 4

internal data class LightSample(
    val mean: Int,
    val low: Double,
    val high: Double,
    val middle: Double,
    val quarter: Double,
) {
    companion object {
        fun solid(color: Int): LightSample {
            val value = luminanceOf(color)

            return LightSample(color, value, value, value, value)
        }
    }
}

/** A small software proof lets us sample the actual crop and gradient before we allocate the destination. */
internal class LightMap(layer: GroundLayer) : AutoCloseable {
    private val room = layer.room
    private val solid = LightSample.solid(layer.tone.color)
    private val sample = when {
        room.ground == CardGround.PLAIN -> null
        room.split && room.ground != CardGround.BOOK && !room.job.hasNote && !room.job.dragged -> null
        else -> createBitmap(COLUMNS, (room.height * SCALE).roundToInt())
    }

    val canvas = sample?.let { bitmap ->
        Canvas(bitmap).apply {
            scale(SCALE, SCALE)
            layer.draw(this)
        }
    }

    fun under(box: CardBox): LightSample {
        val bitmap = sample ?: return solid
        val left = (box.left * SCALE).roundToInt().coerceIn(0, bitmap.width - 1)
        val top = (box.top * SCALE).roundToInt().coerceIn(0, bitmap.height - 1)
        val width = (box.width * SCALE).roundToInt().coerceIn(1, bitmap.width - left)
        val height = (box.height * SCALE).roundToInt().coerceIn(1, bitmap.height - top)
        val pixels = IntArray(width * height)

        bitmap.getPixels(pixels, 0, width, left, top, width, height)

        return distribution(pixels)
    }

    override fun close() {
        sample?.recycle()
    }
}

private val reds = DoubleArray(CHANNEL + 1) { luminanceOf(it shl RED) }
private val greens = DoubleArray(CHANNEL + 1) { luminanceOf(it shl GREEN) }
private val blues = DoubleArray(CHANNEL + 1) { luminanceOf(it) }

internal fun distribution(pixels: IntArray): LightSample {
    val step = maxOf(1, pixels.size / SAMPLES)
    val levels = DoubleArray((pixels.size - 1) / step + 1)
    var red = 0
    var green = 0
    var blue = 0

    for (index in levels.indices) {
        val pixel = pixels[index * step]
        val r = pixel shr RED and CHANNEL
        val g = pixel shr GREEN and CHANNEL
        val b = pixel and CHANNEL

        levels[index] = reds[r] + greens[g] + blues[b]
        red += r
        green += g
        blue += b
    }

    levels.sort()

    val count = levels.size
    val mean = Color.BLACK or (((red + count / 2) / count) shl RED) or
        (((green + count / 2) / count) shl GREEN) or ((blue + count / 2) / count)

    return LightSample(
        mean = mean,
        low = levels[(count * TAIL).toInt()],
        high = levels[(count * (1 - TAIL)).toInt()],
        middle = levels[count / 2],
        quarter = levels[count / QUARTER],
    )
}
