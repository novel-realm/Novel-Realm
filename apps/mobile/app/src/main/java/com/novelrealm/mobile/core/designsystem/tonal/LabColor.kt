package com.novelrealm.mobile.core.designsystem.tonal

import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private const val WHITE_X = 0.95047
private const val WHITE_Z = 1.08883
private const val EPSILON = 216.0 / 24389.0
private const val KAPPA = 24389.0 / 27.0
private const val LIGHTNESS_SCALE = 116.0
private const val LIGHTNESS_OFFSET = 16.0
private const val A_SCALE = 500.0
private const val B_SCALE = 200.0
private const val FULL_TURN = 360.0
private const val GAMUT_SLACK = 1e-4

internal interface LabComponents {
    val l: Double
    val a: Double
    val b: Double
    val chroma: Double get() = hypot(a, b)
    val hue: Double get() = (Math.toDegrees(atan2(b, a)) + FULL_TURN) % FULL_TURN
}

/**
 * A colour in CIE L*a*b* under D65. [l] is the tone Material 3 counts contrast in, from 0 (black) to 100 (white):
 * two colours keep the contrast of their tones whatever their hue and chroma.
 */
internal data class Lab(override val l: Double, override val a: Double, override val b: Double) : LabComponents {
    companion object {
        /** The rows of the sRGB to XYZ matrix, then of its inverse, for D65. */
        val TO_XYZ = listOf(
            doubleArrayOf(0.41233895, 0.35762064, 0.18051042),
            doubleArrayOf(0.2126, 0.7152, 0.0722),
            doubleArrayOf(0.01932141, 0.11916382, 0.95034478),
        )

        val TO_RGB = listOf(
            doubleArrayOf(3.2413774792388685, -1.5376652402851851, -0.49885366846268053),
            doubleArrayOf(-0.9691452513005321, 1.8758853451067872, 0.04156585616912061),
            doubleArrayOf(0.05562093689691305, -0.20395524564742123, 1.0571799111220335),
        )

        fun polar(tone: Double, chroma: Double, hue: Double): Lab {
            val radians = Math.toRadians(hue)

            return Lab(tone, chroma * cos(radians), chroma * sin(radians))
        }
    }
}

internal fun DoubleArray.dot(first: Double, second: Double, third: Double): Double =
    this[0] * first + this[1] * second + this[2] * third

internal fun labOf(argb: Int): Lab {
    val (red, green, blue) = linearChannels(argb)
    val (toX, toY, toZ) = Lab.TO_XYZ
    val x = toX.dot(red, green, blue) / WHITE_X
    val y = toY.dot(red, green, blue)
    val z = toZ.dot(red, green, blue) / WHITE_Z
    val fy = labF(y)

    return Lab(LIGHTNESS_SCALE * fy - LIGHTNESS_OFFSET, A_SCALE * (labF(x) - fy), B_SCALE * (fy - labF(z)))
}

/** The linear sRGB of [lab], each channel from 0 to 1 when the colour is in gamut. */
internal fun linearOf(lab: Lab): DoubleArray {
    val fy = (lab.l + LIGHTNESS_OFFSET) / LIGHTNESS_SCALE
    val x = labInverse(lab.a / A_SCALE + fy) * WHITE_X
    val y = if (lab.l > KAPPA * EPSILON) fy * fy * fy else lab.l / KAPPA
    val z = labInverse(fy - lab.b / B_SCALE) * WHITE_Z

    return Lab.TO_RGB.map { it.dot(x, y, z) }.toDoubleArray()
}

internal fun inGamut(lab: Lab): Boolean = linearOf(lab).all { it in -GAMUT_SLACK..1 + GAMUT_SLACK }

/** The opaque sRGB colour of [lab], its channels clamped into the gamut. */
internal fun argbOf(lab: Lab): Int {
    val (red, green, blue) = linearOf(lab)

    return argbOf(red, green, blue)
}

private fun labF(ratio: Double): Double =
    if (ratio > EPSILON) cbrt(ratio) else (KAPPA * ratio + LIGHTNESS_OFFSET) / LIGHTNESS_SCALE

private fun labInverse(f: Double): Double {
    val cube = f * f * f

    return if (cube > EPSILON) cube else (LIGHTNESS_SCALE * f - LIGHTNESS_OFFSET) / KAPPA
}
