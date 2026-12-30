package com.novelrealm.mobile.core.carddraw.decor

import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.RectF
import androidx.core.graphics.withTranslation
import com.novelrealm.mobile.core.carddraw.stroke.InkPoint
import com.novelrealm.mobile.core.carddraw.stroke.fill
import com.novelrealm.mobile.core.carddraw.stroke.ribbon
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

private val TILT = Math.toDegrees(-0.07).toFloat()
private const val STEPS = 30
private const val TANGENT_OFFSET = 5
private const val LINE_INDENT = 0.12f
private const val LINE_HEIGHT = 0.92f
private const val BARB_TAPER = 0.4
private const val TIP_TURN = 0.97
private const val BEND = -0.22
private const val WEIGHT = 5.0

private inline fun String.noteLines(paint: Paint, action: (String, Float, Float) -> Unit) {
    split('\n').forEachIndexed { index, line ->
        val x = index * paint.textSize * LINE_INDENT
        val y = index * paint.textSize * LINE_HEIGHT

        if (line.isNotBlank()) action(line, x, y)
    }
}

internal fun noteBounds(text: String, paint: Paint): RectF {
    val bounds = RectF()
    val rotate = Matrix().apply { setRotate(TILT) }
    val ink = Rect()
    val box = RectF()

    text.noteLines(paint) { line, x, y ->
        paint.getTextBounds(line, 0, line.length, ink)
        box.set(ink)
        box.offset(x, y)
        rotate.mapRect(box)
        bounds.union(box)
    }

    return bounds
}

internal fun note(canvas: Canvas, text: String, origin: PointF, paint: Paint) {
    canvas.withTranslation(origin.x, origin.y) {
        rotate(TILT)
        text.noteLines(paint) { line, x, y -> drawText(line, x, y, paint) }
    }
}

internal fun hook(canvas: Canvas, from: PointF, to: PointF, color: Int) {
    val end = InkPoint(to.x.toDouble(), to.y.toDouble())
    val curve = hookCurve(InkPoint(from.x.toDouble(), from.y.toDouble()), end)
    val approach = curve[curve.lastIndex - TANGENT_OFFSET]
    val angle = atan2(end.y - approach.y, end.x - approach.x)
    val paint = fill(color)

    canvas.ribbon(curve, paint) { position ->
        val pressure = 0.8 + 0.25 * sin(position * 5)

        WEIGHT * pressure
    }

    val long = barb(end, angle, turn = 2.55, length = 24.0)
    val short = barb(end, angle, turn = -2.7, length = 20.0)

    for (points in listOf(long, short)) {
        canvas.ribbon(points, paint) { position ->
            val pressure = 1 - position * BARB_TAPER

            WEIGHT * pressure
        }
    }
}

internal fun hookCurve(start: InkPoint, end: InkPoint): List<InkPoint> {
    val controlX = (start.x + end.x) / 2 + (end.y - start.y) * BEND
    val controlY = (start.y + end.y) / 2 - (end.x - start.x) * BEND

    return List(STEPS + 1) { step ->
        val progress = step.toDouble() / STEPS
        val x = quadratic(start.x, controlX, end.x, progress)
        val y = quadratic(start.y, controlY, end.y, progress)

        InkPoint(x, y)
    }
}

private fun quadratic(start: Double, control: Double, end: Double, progress: Double): Double {
    val rest = 1 - progress

    return rest * rest * start + 2 * rest * progress * control + progress * progress * end
}

private fun barb(end: InkPoint, angle: Double, turn: Double, length: Double): List<InkPoint> {
    val mid = angle + turn
    val tip = angle + turn * TIP_TURN

    return listOf(end, InkPoint(end.x + cos(mid) * length / 2, end.y + sin(mid) * length / 2 + 1),
        InkPoint(end.x + cos(tip) * length, end.y + sin(tip) * length))
}
