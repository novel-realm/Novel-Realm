package com.novelrealm.mobile.core.carddraw.press

/**
 * A pen measures its width in x-heights and its clearance in line heights. The [letters] go from the highest to the
 * lowest ink around the baseline when a highlighter must cover them whole.
 */
data class TypedText(
    val xh: Float,
    val lh: Float,
    val lines: List<TypedLine>,
    val letters: ClosedFloatingPointRange<Float>? = null,
)

/** [y] is the baseline and [x1] is the right edge of the line, even for a mark over part of it. */
data class TypedLine(val y: Float, val x1: Float, val runs: List<TypedRun>)

data class TypedRun(val x0: Float, val x1: Float)

data class CardBox(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top

    internal fun meets(other: CardBox): Boolean =
        left < other.right && other.left < right && top < other.bottom && other.top < bottom
}
