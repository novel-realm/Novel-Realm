package com.novelrealm.mobile.core.ui.image

import android.graphics.Bitmap
import android.graphics.Color
import androidx.core.graphics.createBitmap

private const val RED_WEIGHT = 0.2126f
private const val GREEN_WEIGHT = 0.7152f
private const val BLUE_WEIGHT = 0.0722f
private const val WHITE = 255f

/** The mean lightness past which a picture counts as light, and the one its lightest pixels are brought back to. */
private const val LIGHT = 0.55f

/** What is left of the lightness of a pixel past [LIGHT], so that the picture keeps its relief. */
private const val RELIEF = 0.25f

/** A picture light as a whole, such as an almost white cover, brought down to [LIGHT]; any other is left as it is. */
internal fun Bitmap.softenedIfLight(): Bitmap {
    val pixels = IntArray(width * height)
    getPixels(pixels, 0, width, 0, 0, width, height)

    if (pixels.sumOf { lightness(it).toDouble() } <= LIGHT * pixels.size) return this

    val softened = IntArray(pixels.size) { softened(pixels[it]) }

    return createBitmap(width, height).apply { setPixels(softened, 0, width, 0, 0, width, height) }
}

private fun softened(pixel: Int): Int {
    val lightness = lightness(pixel)

    if (lightness <= LIGHT) return pixel

    val share = (LIGHT + (lightness - LIGHT) * RELIEF) / lightness

    fun channel(value: Int): Int = (value * share).toInt()

    return Color.rgb(channel(Color.red(pixel)), channel(Color.green(pixel)), channel(Color.blue(pixel)))
}

private fun lightness(pixel: Int): Float =
    (RED_WEIGHT * Color.red(pixel) + GREEN_WEIGHT * Color.green(pixel) + BLUE_WEIGHT * Color.blue(pixel)) / WHITE
