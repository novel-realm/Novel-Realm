package com.novelrealm.mobile.core.carddraw.decor

import android.graphics.Canvas
import android.graphics.Paint
import com.novelrealm.mobile.core.carddraw.stroke.InkPoint
import com.novelrealm.mobile.core.carddraw.stroke.dot
import com.novelrealm.mobile.core.carddraw.stroke.ribbon
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

private const val STEPS = 40
private const val FIRST_BUD = 10
private const val SECOND_BUD = 20

internal class Tendril(origin: InkPoint, angle: Double, private val length: Double, private val turn: Double) {
    val points = buildList<InkPoint> {
        add(origin)

        var direction = angle

        repeat(STEPS) { i ->
            val fraction = i.toDouble() / STEPS
            direction += turn * (0.018 + fraction.pow(2.2) * 0.3)

            val step = length / STEPS * (1 - fraction * 0.55)
            val point = last()
            add(InkPoint(point.x + cos(direction) * step, point.y + sin(direction) * step))
        }
    }

    fun draw(canvas: Canvas, paint: Paint, thickness: Double) {
        val secondary = thickness * 0.74
        stem(canvas, paint, thickness)
        branch(FIRST_BUD, scale = 0.52).stem(canvas, paint, secondary)
        branch(SECOND_BUD, scale = 0.42).stem(canvas, paint, secondary)
    }

    private fun branch(index: Int, scale: Double): Tendril {
        val origin = points[index]
        val previous = points[index - 1]
        val angle = atan2(origin.y - previous.y, origin.x - previous.x) - turn * 0.55

        return Tendril(origin, angle, length * scale, -turn)
    }

    private fun stem(canvas: Canvas, paint: Paint, thickness: Double) {
        canvas.ribbon(points, paint) { progress ->
            val taper = (1 - progress * 0.62) * (if (progress > 0.94) 1.5 else 1.0)

            thickness * taper
        }

        val radius = thickness * 0.85
        canvas.dot(points.last(), radius, paint)
    }
}
