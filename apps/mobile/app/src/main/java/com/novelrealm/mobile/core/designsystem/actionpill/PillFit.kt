package com.novelrealm.mobile.core.designsystem.actionpill

import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace

internal val PillInset = NrSpace.xs
internal val PillIconSize = NrSize.iconCompact
internal val PillIconGap = NrSpace.sm

private val WidestSide = 10.5.dp
private val NarrowestSide = NrSpace.xs + NrSpace.hair

/** Where a pill sets the names of its actions: [Beside] their icons, [Under] them, or [Listed], one action a line. */
internal enum class PillArrangement { Beside, Under, Listed }

/** The [arrangement] of a pill, each action padded by [side] pixels on its left and its right. */
internal data class PillFit(val arrangement: PillArrangement, val side: Int)

/** The first arrangement that shows whole [names], given by their widths, in [room], all in pixels. */
internal fun Density.fitPill(names: List<Int>, room: Int): PillFit {
    val beside = names.map { PillIconSize.roundToPx() + PillIconGap.roundToPx() + it }

    return sideInRow(beside, room)?.let { PillFit(PillArrangement.Beside, it) }
        ?: sideInRow(names, room)?.let { PillFit(PillArrangement.Under, it) }
        ?: PillFit(PillArrangement.Listed, WidestSide.roundToPx())
}

/**
 * The padding that one row of labels of these [widths] leaves each of them in [room], or null when too narrow. A short
 * label counts for what a touch target needs.
 */
private fun Density.sideInRow(widths: List<Int>, room: Int): Int? {
    val shortest = NrSize.touch.roundToPx() - NarrowestSide.roundToPx() * 2
    val left = room - PillInset.roundToPx() * 2 - widths.sumOf { it.coerceAtLeast(shortest) }
    val side = left / (widths.size * 2)

    return side.coerceAtMost(WidestSide.roundToPx()).takeIf { it >= NarrowestSide.roundToPx() }
}
