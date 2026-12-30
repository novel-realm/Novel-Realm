package com.novelrealm.mobile.core.carddraw.stroke

import kotlin.math.abs

private const val INCREMENT = 0x6D2B79F5
private const val UINT_RANGE = 4294967296.0
private const val FIRST_SHIFT = 15
private const val SECOND_SHIFT = 7
private const val FINAL_SHIFT = 14
private const val MIX_BITS = 61
private const val PERIOD = 64
private const val CUBIC = 3

/** Mulberry32 relies on wrapping Int arithmetic. Only the final word is unsigned. */
internal class CardRandom(private var state: Int) {
    operator fun invoke(): Double {
        state += INCREMENT

        val first = (state xor (state ushr FIRST_SHIFT)) * (state or 1)
        val mixed = (first + (first xor (first ushr SECOND_SHIFT)) * (first or MIX_BITS)) xor first

        return (mixed xor (mixed ushr FINAL_SHIFT)).toUInt().toDouble() / UINT_RANGE
    }
}

internal class Drift(seed: Int, private val step: Double) {
    private val samples = CardRandom(seed).let { random -> DoubleArray(PERIOD) { random() * 2 - 1 } }

    operator fun invoke(x: Double): Double {
        val position = abs(x) / step
        val index = position.toInt()
        val fraction = position - index
        val weight = fraction * fraction * (CUBIC - 2 * fraction)

        return samples[index % PERIOD] * (1 - weight) + samples[(index + 1) % PERIOD] * weight
    }
}
