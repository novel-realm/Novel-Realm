package com.novelrealm.mobile.core.designsystem.bounding

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.theme.materialColors

private val AROUND = 7.dp
private val AROUND_CORNER = 6.dp
private val INSIDE = 3.dp
private val INSIDE_CORNER = 12.dp
private val HANDLE = 9.dp
private val HANDLE_EDGE = 2.5.dp

/**
 * What a finger holds on the canvas of an editor: its [box], in pixels of what the ring is drawn over. The ring runs
 * around words and just [inside] a picture that fills the canvas. A [sizable] one has a round handle at its end corner.
 */
@Immutable
data class NrBounding(val box: Rect, val inside: Boolean = false, val sizable: Boolean = false) {
    internal fun ring(density: Density): Rect = with(density) {
        box.inflate(if (inside) -INSIDE.toPx() else AROUND.toPx())
    }

    /** Whether a finger at [point] takes the handle rather than what the ring surrounds. */
    fun holdsHandle(point: Offset, density: Density): Boolean {
        val reach = with(density) { (NrSize.touch / 2).toPx() }

        return sizable && (point - ring(density).bottomRight).getDistance() <= reach
    }
}

/**
 * The ring of what [bounding] says is held, over the content. It is read while drawing, so that the ring follows a
 * finger without composing anything.
 */
@Composable
fun Modifier.nrBounding(bounding: () -> NrBounding?): Modifier {
    val colors = materialColors()

    return drawWithContent {
        drawContent()
        bounding()?.let { drawBounding(it, colors.accentInk, colors.canvas) }
    }
}

/** A hairline down the middle of the content while [shown] says that what a finger moves stands on it. */
@Composable
fun Modifier.nrCentreGuide(shown: () -> Boolean): Modifier {
    val line = materialColors().accentInk

    return drawWithContent {
        drawContent()

        if (shown()) {
            drawLine(line, Offset(center.x, 0f), Offset(center.x, size.height), NrLayout.hairline.toPx())
        }
    }
}

private fun DrawScope.drawBounding(bounding: NrBounding, accent: Color, ground: Color) {
    val stroke = NrLayout.focusStroke.toPx()
    val ring = bounding.ring(this)
    val line = ring.deflate(stroke / 2)
    val corner = (if (bounding.inside) INSIDE_CORNER else AROUND_CORNER).toPx() - stroke / 2

    drawRoundRect(accent, line.topLeft, line.size, CornerRadius(corner), Stroke(stroke))

    if (bounding.sizable) {
        drawCircle(ground, (HANDLE + HANDLE_EDGE).toPx(), ring.bottomRight)
        drawCircle(accent, HANDLE.toPx(), ring.bottomRight)
    }
}
