package com.novelrealm.mobile.core.designsystem.surface

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout

/** Draws the content [by] higher than its place, over what precedes it, and takes only what is left of its height. */
fun Modifier.overlapping(by: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val shift = by.roundToPx()

    layout(placeable.width, (placeable.height - shift).coerceAtLeast(0)) { placeable.place(0, -shift) }
}

/** Cuts a round piece out of what it covers, with a ring in the [color] behind both. */
fun Modifier.ringed(color: Color): Modifier = background(color, NrShape.pill).padding(NrLayout.focusStroke)
