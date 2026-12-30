package com.novelrealm.mobile.core.carddraw.press

import com.novelrealm.mobile.core.designsystem.tonal.luminanceOf
import kotlin.math.roundToInt

internal object CardContrast {
    const val CHANNEL = 255
    const val ALPHA = 24
    const val GREEN = 8
    const val RED = 16

    private const val LIGHT_INK = .4
    private const val DARK_GROUND = .2
    private const val STRIP_MIDPOINT = .25
    private const val BRUSH_MIDPOINT = .3
    private const val MARKER_MIDPOINT = .2
    private const val DARK = 0xFF1B1714.toInt()
    private const val IVORY = 0xFFFFF9EE.toInt()

    fun lightInk(luminance: Double): Boolean = luminance > LIGHT_INK

    fun darkGround(color: Int): Boolean = luminanceOf(color) < DARK_GROUND

    fun stripInk(paper: Int, light: Int = IVORY): Int = if (luminanceOf(paper) > STRIP_MIDPOINT) DARK else light

    fun brushInk(brush: Int): Int = if (luminanceOf(brush) > BRUSH_MIDPOINT) DARK else IVORY

    fun inkOnMarker(marker: Int, light: Int): Int = if (luminanceOf(marker) > MARKER_MIDPOINT) DARK else light

    /** The press mixes opaque, encoded sRGB channels, including the final rounding to a byte. */
    fun mix(first: Int, second: Int, fraction: Float): Int =
        channels(first, second) { a, b -> (a + (b - a) * fraction).roundToInt() }

    /** What a [dye] laid over a [ground] lets through, as `PorterDuff.Mode.MULTIPLY` paints it. */
    fun multiply(ground: Int, dye: Int): Int = channels(ground, dye) { a, b -> a * b / CHANNEL }

    private inline fun channels(first: Int, second: Int, blend: (Int, Int) -> Int): Int {
        var color = CHANNEL shl ALPHA

        for (shift in intArrayOf(RED, GREEN, 0)) {
            color = color or (blend(first shr shift and CHANNEL, second shr shift and CHANNEL) shl shift)
        }

        return color
    }
}
