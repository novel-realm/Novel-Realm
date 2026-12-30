package com.novelrealm.mobile.feature.forge.edit

import com.novelrealm.mobile.core.data.card.recipe.CardLook
import kotlin.math.abs
import kotlin.math.roundToInt

private const val NATURAL = 0.03f
private const val HUNDRED = 100
private const val WHOLE = 100f
private const val LOWEST_SPLIT = .34f
private const val EVEN_SPLIT = .5f
private const val HIGHEST_SPLIT = .68f
private const val FAINTEST_MARK = 15f
private const val SMALLEST = .5f
private const val LARGEST = 1.5f

/** What a slider sets, within [range]; two fingers go as far as [reach]. */
internal enum class CardLevel(
    val range: ClosedFloatingPointRange<Float>,
    private val resting: Float,
    private val reach: ClosedFloatingPointRange<Float> = range,
) {
    DIM(0f..WHOLE, 0f),
    BLUR(0f..WHOLE, 0f),
    SPLIT(LOWEST_SPLIT..HIGHEST_SPLIT, EVEN_SPLIT),
    MATTER(0f..WHOLE, CardLook.MATTER_STRENGTH.toFloat()),
    MARKER(FAINTEST_MARK..WHOLE, CardLook.MARK_STRENGTH.toFloat()),
    SIZE(SMALLEST..LARGEST, 1f, SMALLEST..2f);

    /** The value set by hand, null while the card chooses it. */
    fun of(look: CardLook): Float? = when (this) {
        DIM -> look.dim?.toFloat()
        BLUR -> look.blur.toFloat()
        SPLIT -> look.split
        MATTER -> look.matterStrength.toFloat()
        MARKER -> (look.markStrength ?: CardLook.MARK_STRENGTH).toFloat()
        SIZE -> look.size.takeUnless { it == 1f }
    }

    fun knob(look: CardLook): Float = (of(look) ?: resting).coerceIn(range)

    fun set(look: CardLook, value: Float): CardLook {
        val level = value.coerceIn(reach)

        return when (this) {
            DIM -> look.copy(dim = level.roundToInt())
            BLUR -> look.copy(blur = level.roundToInt())
            SPLIT -> look.copy(split = level.hundredths())
            MATTER -> look.copy(matterStrength = level.roundToInt())
            MARKER -> look.copy(markStrength = level.roundToInt())
            SIZE -> look.copy(size = if (abs(level - 1f) < NATURAL) 1f else level.hundredths())
        }
    }

    /** The value of the knob in percent: of its own scale, or as it is for a size. */
    fun percent(look: CardLook): Int? = of(look)?.let { value ->
        when (this) {
            SIZE -> (value * HUNDRED).roundToInt()
            SPLIT -> ((value - range.start) / (range.endInclusive - range.start) * HUNDRED).roundToInt()
            else -> value.roundToInt()
        }
    }
}

private fun Float.hundredths(): Float = (this * HUNDRED).roundToInt() / HUNDRED.toFloat()
