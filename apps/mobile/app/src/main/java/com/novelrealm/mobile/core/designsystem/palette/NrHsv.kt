package com.novelrealm.mobile.core.designsystem.palette

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import android.graphics.Color as AndroidColor

private const val PARTS = 3

/**
 * A colour as its picker holds it: a [hue] from 0 to 360, a [saturation] and a [value] from 0 to 1. A grey or a black
 * has no hue of its own: kept this way, the picker does not lose the one it stood on.
 */
@Immutable
data class NrHsv(val hue: Float, val saturation: Float, val value: Float) {
    val color: Color get() = Color.hsv(hue.coerceIn(0f, FULL_HUE), saturation, value)

    /** The same hue at its most vivid. */
    val vivid: Color get() = Color.hsv(hue.coerceIn(0f, FULL_HUE), 1f, 1f)

    companion object {
        const val FULL_HUE = 360f

        fun of(color: Color): NrHsv {
            val parts = FloatArray(PARTS)
            AndroidColor.colorToHSV(color.toArgb(), parts)

            return NrHsv(parts[0], parts[1], parts[2])
        }
    }
}
