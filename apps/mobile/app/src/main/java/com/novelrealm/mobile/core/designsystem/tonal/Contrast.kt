package com.novelrealm.mobile.core.designsystem.tonal

private const val CONTRAST_FLARE = 0.05

/** The relative luminance of WCAG, from 0 to 1. */
internal fun luminanceOf(argb: Int): Double {
    val (red, green, blue) = linearChannels(argb)

    return Lab.TO_XYZ[1].dot(red, green, blue)
}

/** The WCAG contrast ratio of two colours, from 1 to 21. */
fun contrastOf(first: Int, second: Int): Double = contrastRatio(luminanceOf(first), luminanceOf(second))

/** A sampled image can supply relative luminances directly. */
internal fun contrastRatio(first: Double, second: Double): Double =
    (maxOf(first, second) + CONTRAST_FLARE) / (minOf(first, second) + CONTRAST_FLARE)
