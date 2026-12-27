package com.novelrealm.mobile.core.ui.image

import android.graphics.Bitmap
import android.graphics.Color

private const val KERNEL_WEIGHT = 4

/** One separable 1:2:1 blur on a thumbnail. Scaling it up supplies the rest of the softness. */
internal fun Bitmap.blurredCopy(): Bitmap {
    val pixels = IntArray(width * height)
    getPixels(pixels, 0, width, 0, 0, width, height)

    val across = IntArray(pixels.size) { i ->
        average(pixels[i - if (i % width > 0) 1 else 0], pixels[i], pixels[i + if (i % width < width - 1) 1 else 0])
    }

    val down = IntArray(pixels.size) { i ->
        average(
            across[(i - width).coerceAtLeast(i % width)],
            across[i],
            across[(i + width).coerceAtMost((height - 1) * width + i % width)],
        )
    }

    return Bitmap.createBitmap(down, width, height, Bitmap.Config.ARGB_8888)
}

private fun average(a: Int, b: Int, c: Int): Int {
    fun channel(component: (Int) -> Int): Int = (component(a) + 2 * component(b) + component(c)) / KERNEL_WEIGHT

    return Color.rgb(channel(Color::red), channel(Color::green), channel(Color::blue))
}
