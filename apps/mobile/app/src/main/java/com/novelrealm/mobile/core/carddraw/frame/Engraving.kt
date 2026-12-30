package com.novelrealm.mobile.core.carddraw.frame

import android.graphics.Canvas
import android.graphics.Paint
import androidx.core.graphics.withRotation
import androidx.core.graphics.withSave
import com.novelrealm.mobile.core.carddraw.decor.Tendril
import com.novelrealm.mobile.core.carddraw.press.CardBox
import com.novelrealm.mobile.core.carddraw.stroke.InkPoint
import com.novelrealm.mobile.core.carddraw.stroke.dot
import com.novelrealm.mobile.core.carddraw.stroke.fill
import com.novelrealm.mobile.core.carddraw.stroke.outline
import com.novelrealm.mobile.core.carddraw.stroke.ribbon
import kotlin.math.cos
import kotlin.math.sin

private const val CORNER = 74f
private const val OPENING = 60f
private const val INSET = 15f
private const val OUTER_LINE = 8f
private const val TOP_ANGLE = 0.785
private const val RIGHT_ANGLE = 2.356
private const val BOTTOM_ANGLE = 3.927
private const val LEFT_ANGLE = 5.498
private const val BUD = 7.0
private const val VINE = 4.6
private const val DIAMOND = 7f
private const val DIAGONAL = 45f

internal fun engraved(canvas: Canvas, area: CardBox, color: Int) {
    val mid = (area.left + area.right) / 2
    val inner = CardBox(area.left + INSET, area.top + INSET, area.right - INSET, area.bottom - INSET)
    val paint = fill(color)
    val gap = OPENING - 10f

    canvas.withSave {
        clipOutRect(mid - OPENING, area.top - gap, mid + OPENING, area.top + gap)
        clipOutRect(mid - OPENING, area.bottom - gap, mid + OPENING, area.bottom + gap)
        drawPath(area.notch(CORNER), outline(color, OUTER_LINE))
        drawPath(inner.notch(CORNER), outline(color, 2f))
    }

    canvas.vines(area.left, area.top, TOP_ANGLE, paint)
    canvas.vines(area.right, area.top, RIGHT_ANGLE, paint)
    canvas.vines(area.right, area.bottom, BOTTOM_ANGLE, paint)
    canvas.vines(area.left, area.bottom, LEFT_ANGLE, paint)
    canvas.fleuron(mid, area.top + DIAMOND, paint)
    canvas.fleuron(mid, area.bottom - DIAMOND, paint)
}

private fun Canvas.vines(x: Float, y: Float, angle: Double, paint: Paint) {
    val origin = InkPoint(x + cos(angle) * 6, y + sin(angle) * 6)
    val first = Tendril(origin, angle - 0.62, 118.0, -1.0)
    val second = Tendril(origin, angle + 0.62, 118.0, 1.0)
    first.draw(this, paint, VINE)
    second.draw(this, paint, VINE)
    dot(origin, BUD, paint)
}

private fun Canvas.fleuron(x: Float, y: Float, paint: Paint) {
    withRotation(DIAGONAL, x, y) {
        drawRect(x - DIAMOND, y - DIAMOND, x + DIAMOND, y + DIAMOND, paint)
    }

    for (side in listOf(-1, 1)) {
        val points = listOf(28.0, 42.0, 58.0).map { InkPoint(x + side * it, y.toDouble()) }
        ribbon(points, paint) { progress ->
            val width = 5 * (1 - progress * 0.85)

            width
        }
    }
}
