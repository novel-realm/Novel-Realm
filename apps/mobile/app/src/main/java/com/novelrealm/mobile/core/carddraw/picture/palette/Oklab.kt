package com.novelrealm.mobile.core.carddraw.picture.palette

import com.novelrealm.mobile.core.designsystem.tonal.LabComponents
import com.novelrealm.mobile.core.designsystem.tonal.argbOf
import com.novelrealm.mobile.core.designsystem.tonal.dot
import com.novelrealm.mobile.core.designsystem.tonal.linearChannels
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.sin

/** Oklab uses lightness from 0 to 1. The matrices operate on linear sRGB, before gamma encoding. */
internal class Oklab(override val l: Double, override val a: Double, override val b: Double) : LabComponents {
    override val hue = super.hue
    override val chroma = super.chroma

    fun argb(): Int {
        val first = cube(TO_L.dot(l, a, b))
        val second = cube(TO_M.dot(l, a, b))
        val third = cube(TO_S.dot(l, a, b))

        return argbOf(RED.dot(first, second, third), GREEN.dot(first, second, third), BLUE.dot(first, second, third))
    }

    fun mix(other: Oklab, share: Double) =
        Oklab(l + (other.l - l) * share, a + (other.a - a) * share, b + (other.b - b) * share)

    private fun cube(value: Double) = value * value * value

    companion object {
        private val FROM_RED_GREEN_BLUE = arrayOf(
            doubleArrayOf(.4122214708, .5363325363, .0514459929),
            doubleArrayOf(.2119034982, .6806995451, .1073969566),
            doubleArrayOf(.0883024619, .2817188376, .6299787005),
        )

        private val LIGHTNESS = doubleArrayOf(.2104542553, .7936177850, -.0040720468)
        private val GREEN_RED = doubleArrayOf(1.9779984951, -2.4285922050, .4505937099)
        private val BLUE_YELLOW = doubleArrayOf(.0259040371, .7827717662, -.8086757660)
        private val TO_L = doubleArrayOf(1.0, .3963377774, .2158037573)
        private val TO_M = doubleArrayOf(1.0, -.1055613458, -.0638541728)
        private val TO_S = doubleArrayOf(1.0, -.0894841775, -1.2914855480)
        private val RED = doubleArrayOf(4.0767416621, -3.3077115913, .2309699292)
        private val GREEN = doubleArrayOf(-1.2684380046, 2.6097574011, -.3413193965)
        private val BLUE = doubleArrayOf(-.0041960863, -.7034186147, 1.7076147010)

        fun from(argb: Int): Oklab {
            val (red, green, blue) = linearChannels(argb)
            val (toL, toM, toS) = FROM_RED_GREEN_BLUE
            val first = cbrt(toL.dot(red, green, blue))
            val second = cbrt(toM.dot(red, green, blue))
            val third = cbrt(toS.dot(red, green, blue))

            return Oklab(LIGHTNESS.dot(first, second, third), GREEN_RED.dot(first, second, third),
                BLUE_YELLOW.dot(first, second, third))
        }

        fun polar(tone: Double, chroma: Double, hue: Double): Oklab {
            val radians = Math.toRadians(hue)

            return Oklab(tone, chroma * cos(radians), chroma * sin(radians))
        }
    }
}
