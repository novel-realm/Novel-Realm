package com.novelrealm.mobile.core.ui.card.alone

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import kotlin.math.roundToInt

/** Where the middle of a card stands on the height of the screen, a little above the middle of the screen itself. */
private const val CENTRE = 440f / 914f

/** The room of a card alone in a [window], in pixels: between [top] and [bottom], and [margin] from its sides. */
@Immutable
internal data class AloneRoom(val window: Size, val top: Float, val bottom: Float, val margin: Float) {
    /** The room between two bars, with space on all four sides. */
    constructor(window: Size, bars: ClosedFloatingPointRange<Float>, density: Density) : this(window,
        with(density) { bars.start + NrSpace.xxl.toPx() }, with(density) { bars.endInclusive - NrSpace.xxl.toPx() },
        with(density) { NrSpace.sm.toPx() })

    /** The place of a card of [ratio], its width over its height, as large as it can be. */
    fun place(ratio: Float): Rect {
        val width = minOf(window.width - 2 * margin, (bottom - top) * ratio).coerceAtLeast(0f)
        val height = width / ratio
        val y = (window.height * CENTRE - height / 2).coerceIn(top, maxOf(top, bottom - height))

        return Rect(Offset((window.width - width) / 2, y), Size(width, height))
    }
}

/** Lays a card out at [ratio], as large as it can be in the [room] its screen keeps between its bars. */
fun Modifier.cardPlace(ratio: Float, room: PaddingValues): Modifier = layout { measurable, constraints ->
    val window = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
    val bottom = window.height - room.calculateBottomPadding().toPx()
    val place = AloneRoom(window, room.calculateTopPadding().toPx()..bottom, this).place(ratio)
    val card = measurable.measure(Constraints.fixed(place.width.roundToInt(), place.height.roundToInt()))

    layout(constraints.maxWidth, constraints.maxHeight) {
        card.place(place.left.roundToInt(), place.top.roundToInt())
    }
}
