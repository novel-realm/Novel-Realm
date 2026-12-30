package com.novelrealm.mobile.core.carddraw.picture.palette

import com.novelrealm.mobile.core.carddraw.picture.analysis.PictureSample
import com.novelrealm.mobile.core.carddraw.press.CardContrast.CHANNEL
import com.novelrealm.mobile.core.carddraw.press.CardContrast.GREEN
import com.novelrealm.mobile.core.carddraw.press.CardContrast.RED
import com.novelrealm.mobile.core.carddraw.press.CardPalette
import com.novelrealm.mobile.core.designsystem.tonal.HueHistogram
import com.novelrealm.mobile.core.designsystem.tonal.MIN_COLOURFUL_SHARE
import com.novelrealm.mobile.core.designsystem.tonal.opaqueEnough
import kotlin.math.abs
import kotlin.math.exp

private const val GRID_SIZE = 96
private const val OPAQUE = 0xFF000000.toInt()
private const val COLORFUL = .022
private const val ALMOST_GRAY = .002
private const val SLATE = 260.0
private const val TINT = .02
private const val HALF_TINT = .01
private const val GRAY_SECOND = .69
private const val BRIGHTNESS_STEP = .25
private const val KEY_MIN = .20
private const val KEY_MAX = .85
private const val KEY_CENTER = .45
private const val KEY_SPREAD = .25
private const val SECOND_MIN = .55
private const val SECOND_MAX = .92
private const val SECOND_CENTER = .76
private const val SECOND_STEP = .28
private const val RICH = .08
private const val HIGHLIGHT = 1.2
private const val SECOND_SPREAD = .11
private const val NEARBY = 25
private const val SAME_HUE_WEIGHT = .18
private const val FALLBACK_TONE = .73
private const val FALLBACK_CHROMA = .07
private const val FULL_TURN = 360
private const val NEIGHBOR = 15
private const val SHADOW = .22
private const val DARK_CENTER = .32
private const val NEIGHBOR_SPREAD = .10
private const val HALF = .5

internal fun picturePalette(sample: PictureSample): CardPalette {
    val colors = sample.colors()

    val key = colors.primary() ?: return monochrome(colors)
    val second = colors.secondary(key)

    return when {
        key.l < KEY_CEILING && second.chroma >= maxOf(RICH, key.chroma * HIGHLIGHT) -> vividPalette(second, key)
        key.chroma < RICH || key.l > KEY_CEILING || key.distanceTo(second) < NEARBY -> vividPalette(key, second)
        else -> tonalPalette(colors.soften(key), second)
    }
}

private fun List<Oklab>.primary(): Oklab? {
    if (isEmpty() || count { it.chroma > COLORFUL } < size * MIN_COLOURFUL_SHARE) return null

    val rich = dominant {
        if (it.l in KEY_MIN..KEY_MAX) it.power.square() * it.weight(KEY_CENTER, KEY_SPREAD) else 0.0
    }

    return rich?.takeIf { it.chroma >= RICH } ?: dominant { it.power * it.weight(KEY_CEILING, KEY_SPREAD) }
}

private fun List<Oklab>.secondary(key: Oklab): Oklab {
    val center = minOf(SECOND_CENTER, key.l + SECOND_STEP)

    return dominant {
        val preference = if (it.distanceTo(key) < NEARBY) SAME_HUE_WEIGHT else 1.0

        if (it.l in SECOND_MIN..SECOND_MAX) preference * it.power * it.weight(center, SECOND_SPREAD) else 0.0
    } ?: Oklab.polar(FALLBACK_TONE, minOf(key.chroma, FALLBACK_CHROMA), key.hue)
}

private fun monochrome(colors: List<Oklab>): CardPalette {
    val size = colors.size.coerceAtLeast(1)
    val mean = Oklab(colors.sumOf { it.l } / size, colors.sumOf { it.a } / size, colors.sumOf { it.b } / size)
    val hue = if (mean.chroma < ALMOST_GRAY) SLATE else mean.hue

    return tonalPalette(
        Oklab.polar(mean.l, TINT, hue),
        Oklab.polar(maxOf(GRAY_SECOND, mean.l + BRIGHTNESS_STEP), HALF_TINT, hue),
    )
}

private fun Double.square() = this * this

private val Oklab.power get() = a * a + b * b

private fun Oklab.weight(center: Double, spread: Double) = exp(-HALF * ((l - center) / spread).square())

private fun Oklab.distanceTo(other: Oklab): Double {
    val distance = abs(hue - other.hue)

    return minOf(distance, FULL_TURN - distance)
}

private inline fun List<Oklab>.dominant(weight: (Oklab) -> Double): Oklab? {
    val votes = HueHistogram(::Oklab)

    for (point in this) {
        val amount = weight(point)

        if (amount > 0) votes.add(point, amount)
    }

    return votes.dominant()
}

/** Bring small saturated details back towards their surroundings without rotating their hue. */
private fun List<Oklab>.soften(key: Oklab): Oklab {
    val center = maxOf(key.l, DARK_CENTER)
    val neighbor = dominant {
        if (it.l > SHADOW && it.distanceTo(key) < NEIGHBOR) it.weight(center, NEIGHBOR_SPREAD) else 0.0
    } ?: return key

    return Oklab.polar((key.l + neighbor.l) * HALF, (key.chroma + neighbor.chroma) * HALF, key.hue)
}

private fun PictureSample.colors(): List<Oklab> {
    val step = (maxOf(width, height) + GRID_SIZE - 1) / GRID_SIZE

    return buildList {
        for (y in 0 until height step step) {
            for (x in 0 until width step step) {
                val color = average(x, y, step)

                if (color != 0) add(Oklab.from(color))
            }
        }
    }
}

private fun PictureSample.average(x: Int, y: Int, step: Int): Int {
    var red = 0
    var green = 0
    var blue = 0
    var count = 0

    for (row in y until minOf(height, y + step)) {
        for (column in x until minOf(width, x + step)) {
            val pixel = pixels[row * width + column]

            if (opaqueEnough(pixel)) {
                red += pixel shr RED and CHANNEL
                green += pixel shr GREEN and CHANNEL
                blue += pixel and CHANNEL
                count++
            }
        }
    }

    if (count == 0) return 0

    return OPAQUE or (red / count shl RED) or (green / count shl GREEN) or (blue / count)
}
