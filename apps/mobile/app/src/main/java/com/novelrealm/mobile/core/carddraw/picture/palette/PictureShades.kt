package com.novelrealm.mobile.core.carddraw.picture.palette

import androidx.core.graphics.ColorUtils
import com.novelrealm.mobile.core.carddraw.press.CardPalette

private const val KEY_FLOOR = .38
internal const val KEY_CEILING = .54
private const val KEY_CHROMA = .16
private const val SECOND_FLOOR = .55
private const val SECOND_CEILING = .80
private const val SECOND_CHROMA = .14
private const val DEEP = .21
private const val DEEP_CHROMA = .05
private const val MID = .34
private const val MID_CHROMA = .09
private const val PALE = .95
private const val PALE_CHROMA = .03
private const val PARCHMENT_HUE = 85.0
private const val PARCHMENT_CHROMA = .02
private const val TINT_SHARE = .28
private const val LIGHT = .97
private const val LIGHT_CHROMA = .012
private const val DARK = .25
private const val DARK_CHROMA = .035

internal fun tonalPalette(key: Oklab, second: Oklab): CardPalette {
    val hue = key.hue
    val chroma = minOf(key.chroma, KEY_CHROMA)
    val paper = Oklab.polar(PALE, PARCHMENT_CHROMA, PARCHMENT_HUE)
    val tint = Oklab.polar(PALE, minOf(chroma, PALE_CHROMA), hue)

    return CardPalette(
        key = Oklab.polar(key.l.coerceIn(KEY_FLOOR, KEY_CEILING), chroma, hue).argb(),
        second = Oklab.polar(
            second.l.coerceIn(SECOND_FLOOR, SECOND_CEILING),
            minOf(second.chroma, SECOND_CHROMA),
            second.hue,
        ).argb(),
        deep = Oklab.polar(DEEP, minOf(chroma, DEEP_CHROMA), hue).argb(),
        mid = Oklab.polar(MID, minOf(chroma, MID_CHROMA), hue).argb(),
        pale = paper.mix(tint, TINT_SHARE).argb(),
        light = Oklab.polar(LIGHT, LIGHT_CHROMA, hue).argb(),
        dark = Oklab.polar(DARK, minOf(chroma, DARK_CHROMA), hue).argb(),
    )
}

private const val CHANNELS = 3
private const val ACCENT_BOOST = 1.1f
private const val NEAR_HUE = 18f
private const val TURN = 360f
private const val BASE_SHARE = .6f
private const val MAX_SATURATION = .75f
private const val VIVID_FLOOR = .30f
private const val VIVID_CEILING = .45f
private const val ACCENT_FLOOR = .62f
private const val ACCENT_CEILING = .75f
private const val GROUND_SATURATION = .8f
private const val DEEP_GROUND = .08f
private const val MID_GROUND = .20f
private const val PALE_GROUND = .93f
private const val PALE_SATURATION = .45f
private const val LIGHT_INK = .967f
private const val LIGHT_SATURATION = .5f
private const val DARK_INK = .12f
private const val DARK_SATURATION = .6f

private class Hsl(color: Oklab) {
    private val channels = FloatArray(CHANNELS).also { ColorUtils.colorToHSL(color.argb(), it) }
    val saturation = minOf(channels[1], MAX_SATURATION)
    val lightness = channels[2]
    val hue = channels[0]
}

/** Bring adjacent hues together before lightening the accent, preserving the stronger saturation. */
internal fun vividPalette(key: Oklab, second: Oklab): CardPalette {
    val base = Hsl(key)
    val accent = Hsl(second)
    val offset = (accent.hue - base.hue + TURN + TURN / 2) % TURN - TURN / 2
    val related = kotlin.math.abs(offset) < NEAR_HUE
    val primary = if (related) maxOf(base.saturation, accent.saturation) else base.saturation
    val saturation = minOf(primary * ACCENT_BOOST, MAX_SATURATION)
    val hue = if (related) (base.hue + offset * (1 - BASE_SHARE) + TURN) % TURN else base.hue
    val other = if (related) saturation else accent.saturation

    fun shade(tone: Float, strength: Float, h: Float = hue) = ColorUtils.HSLToColor(floatArrayOf(h, strength, tone))

    val accentHue = if (related) hue else accent.hue

    return CardPalette(
        key = shade(base.lightness.coerceIn(VIVID_FLOOR, VIVID_CEILING), saturation),
        second = shade(accent.lightness.coerceIn(ACCENT_FLOOR, ACCENT_CEILING), other, accentHue),
        deep = shade(DEEP_GROUND, saturation * GROUND_SATURATION),
        mid = shade(MID_GROUND, saturation * GROUND_SATURATION),
        pale = shade(PALE_GROUND, minOf(other, PALE_SATURATION), accentHue),
        light = shade(LIGHT_INK, LIGHT_SATURATION),
        dark = shade(DARK_INK, saturation * DARK_SATURATION),
    )
}
