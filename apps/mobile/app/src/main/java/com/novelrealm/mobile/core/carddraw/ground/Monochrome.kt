package com.novelrealm.mobile.core.carddraw.ground

import android.graphics.Color
import com.novelrealm.mobile.core.carddraw.picture.analysis.PictureSample
import com.novelrealm.mobile.core.carddraw.press.CardContrast.CHANNEL
import com.novelrealm.mobile.core.carddraw.press.CardContrast.mix
import kotlin.math.pow

private const val LUMINANCE_STEPS = CHANNEL + 1
private const val HISTOGRAM_STRIDE = 4
private const val TAIL = .02f
private const val FLOOR_LIMIT = 200
private const val MINIMUM_SPAN = 40
private const val CURVE = 1.15f
private const val DEEP_BLACK = .45f
private const val INK_BLACK = .88f
private const val MIDDLE_BLACK = .52f
private const val PALE = .3f
private const val LIGHT = .7f

internal class Monochrome(tone: GroundTone) {
    private val key = tone.key
    private val deep = if (tone.automatic) mix(tone.palette.deep, Color.BLACK, DEEP_BLACK) else
        mix(key, Color.BLACK, INK_BLACK)
    private val middle = if (tone.automatic) tone.palette.mid else mix(key, Color.BLACK, MIDDLE_BLACK)
    private val stops = intArrayOf(deep, middle, key, mix(key, Color.WHITE, PALE), mix(key, Color.WHITE, LIGHT))

    fun tint(sample: PictureSample) {
        val pixels = sample.pixels
        val histogram = IntArray(LUMINANCE_STEPS)

        for (i in pixels.indices) {
            val level = sample.brightness(i).toInt().coerceIn(0, CHANNEL)
            pixels[i] = level

            if (i % HISTOGRAM_STRIDE == 0) histogram[level]++
        }

        val range = range(histogram, pixels.size)
        val ramp = IntArray(LUMINANCE_STEPS) { color(it, range) }

        for (i in pixels.indices) pixels[i] = ramp[pixels[i]]
    }

    private fun range(histogram: IntArray, countPixels: Int): IntRange {
        val tail = countPixels * TAIL / HISTOGRAM_STRIDE
        var low = 0
        var high = CHANNEL
        var count = histogram[low]

        while (low < FLOOR_LIMIT && count < tail) count += histogram[++low]

        count = histogram[high]

        while (high > low + MINIMUM_SPAN && count < tail) count += histogram[--high]

        return low..high
    }

    private fun color(level: Int, range: IntRange): Int {
        val fraction = (level - range.first).toFloat() / (range.last - range.first)
        val index = fraction.coerceIn(0f, 1f).pow(CURVE) * stops.lastIndex
        val start = minOf(stops.lastIndex - 1, index.toInt())

        return mix(stops[start], stops[start + 1], index - start)
    }
}
