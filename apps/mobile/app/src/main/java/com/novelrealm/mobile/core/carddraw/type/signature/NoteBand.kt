package com.novelrealm.mobile.core.carddraw.type.signature

import kotlin.math.abs

internal data class NoteBand(val top: Float, val bottom: Float) {
    val height: Float get() = bottom - top

    fun place(desired: Float, ink: NoteBand, occupied: List<NoteBand>): NoteBand {
        val free = occupied.fold(listOf(this)) { gaps, block ->
            gaps.flatMap { gap -> gap.excluding(block) }
        }

        val choices = free.filter { it.height >= ink.height }
        val nearest = choices.minByOrNull { abs(it.baseline(desired, ink) - desired) }

        return nearest ?: free.maxByOrNull { it.height } ?: this
    }

    fun baseline(desired: Float, ink: NoteBand): Float {
        val first = top - ink.top
        val last = bottom - ink.bottom

        return desired.coerceIn(first, maxOf(first, last))
    }

    private fun excluding(block: NoteBand): List<NoteBand> = buildList {
        if (block.top > top) add(NoteBand(top, minOf(bottom, block.top)))

        if (block.bottom < bottom) add(NoteBand(maxOf(top, block.bottom), bottom))
    }
}
