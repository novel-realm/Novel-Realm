package com.novelrealm.mobile.feature.reader.quote.toolbar

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntSize

internal data class ToolbarSpacing(val gap: Float, val clearanceBelow: Float, val edgeMargin: Float)

internal data class ToolbarPlacement(val offset: Offset, val above: Boolean)

/**
 * Above the first line of a selection, else under its last one. A selection that leaves room at neither end takes the
 * toolbar on its first lines, clear of both handles.
 */
internal fun ToolbarSpacing.place(start: Rect, end: Rect, area: Size, toolbar: IntSize): ToolbarPlacement {
    val above = start.top - gap - toolbar.height
    val below = end.bottom + clearanceBelow
    val fitsAbove = above >= edgeMargin
    val fitsBelow = below + toolbar.height <= area.height - edgeMargin
    val y = when {
        fitsAbove -> above
        fitsBelow -> below
        else -> start.bottom + clearanceBelow
    }

    val x = (start.center.x + end.center.x - toolbar.width) / 2
    val offset = Offset(insideMargins(x, area.width - toolbar.width), insideMargins(y, area.height - toolbar.height))

    return ToolbarPlacement(offset, above = fitsAbove)
}

/** The nearest place to [place] that keeps both margins of [room], or its middle when it is too small for them. */
private fun ToolbarSpacing.insideMargins(place: Float, room: Float): Float {
    val margin = edgeMargin.coerceAtMost(room / 2).coerceAtLeast(0f)

    return place.coerceIn(margin, (room - margin).coerceAtLeast(margin))
}
