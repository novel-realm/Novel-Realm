package com.novelrealm.mobile.core.designsystem.tonal

import kotlin.math.pow
import kotlin.math.roundToInt

private const val CHANNEL_MAX = 255.0
private const val CHANNEL_MASK = 0xFF
private const val RED_SHIFT = 16
private const val GREEN_SHIFT = 8
private const val OPAQUE = 0xFF000000.toInt()
private const val LINEAR_KNEE = 0.04045
private const val LINEAR_SLOPE = 12.92
private const val GAMMA_OFFSET = 0.055
private const val GAMMA_SCALE = 1.055
private const val GAMMA = 2.4
private const val ENCODED_KNEE = 0.0031308

private val linearValues = DoubleArray(CHANNEL_MASK + 1) { linear(it / CHANNEL_MAX) }

internal fun linearChannels(argb: Int): DoubleArray = doubleArrayOf(
    linearValues[argb shr RED_SHIFT and CHANNEL_MASK],
    linearValues[argb shr GREEN_SHIFT and CHANNEL_MASK],
    linearValues[argb and CHANNEL_MASK],
)

internal fun argbOf(red: Double, green: Double, blue: Double): Int =
    OPAQUE or (encoded(red) shl RED_SHIFT) or (encoded(green) shl GREEN_SHIFT) or encoded(blue)

private fun linear(channel: Double): Double =
    if (channel <= LINEAR_KNEE) channel / LINEAR_SLOPE else ((channel + GAMMA_OFFSET) / GAMMA_SCALE).pow(GAMMA)

private fun encoded(linear: Double): Int {
    val clamped = linear.coerceIn(0.0, 1.0)
    val channel = if (clamped <= ENCODED_KNEE) clamped * LINEAR_SLOPE
        else GAMMA_SCALE * clamped.pow(1 / GAMMA) - GAMMA_OFFSET

    return (channel * CHANNEL_MAX).roundToInt().coerceIn(0, CHANNEL_MASK)
}
