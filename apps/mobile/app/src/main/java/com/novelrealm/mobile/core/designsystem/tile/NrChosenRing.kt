package com.novelrealm.mobile.core.designsystem.tile

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout

private val RING = 2.5.dp

/**
 * The ring of the chosen one of an editor, drawn outside its bounds and a [gap] away, so that nothing moves when the
 * choice does. [corner] is that of what it surrounds.
 */
internal fun Modifier.chosenRing(color: Color, corner: Dp, gap: Dp): Modifier = drawBehind {
    outline(color, corner, -(gap + RING / 2), RING)
}

/** A faint line inside the edge of a fill, which keeps a dark one visible in a dark room. */
internal fun Modifier.innerHairline(color: Color, corner: Dp): Modifier = drawBehind {
    outline(color, corner, NrLayout.hairline / 2, NrLayout.hairline)
}

private fun DrawScope.outline(color: Color, corner: Dp, inset: Dp, stroke: Dp) {
    val edge = inset.toPx()

    drawRoundRect(color, Offset(edge, edge), Size(size.width - edge * 2, size.height - edge * 2),
        CornerRadius((corner - inset).toPx()), Stroke(stroke.toPx()))
}
