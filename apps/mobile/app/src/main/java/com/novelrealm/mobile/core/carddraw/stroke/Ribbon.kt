package com.novelrealm.mobile.core.carddraw.stroke

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import com.novelrealm.mobile.core.carddraw.press.CardContrast
import com.novelrealm.mobile.core.carddraw.press.CardPress
import kotlin.math.hypot
import kotlin.math.roundToInt

private const val BRISTLE_WIDTH = 4
private const val RGB = 0xFFFFFF

internal data class InkPoint(val x: Double, val y: Double)

internal fun fill(tint: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tint }

internal fun outline(tint: Int, width: Float) = fill(tint).apply {
    style = Paint.Style.STROKE
    strokeWidth = width
}

internal fun fade(color: Int, opacity: Double): Int {
    val alpha = (opacity.coerceIn(0.0, 1.0) * CardContrast.CHANNEL).roundToInt()

    return (color and RGB) or (alpha shl CardContrast.ALPHA)
}

internal fun polygon(points: List<InkPoint>) = Path().apply {
    moveTo(points.first().x.toFloat(), points.first().y.toFloat())

    for (i in 1..points.lastIndex) {
        lineTo(points[i].x.toFloat(), points[i].y.toFloat())
    }

    close()
}

internal fun ribbonEdges(points: List<InkPoint>, width: (Double) -> Double): List<InkPoint> {
    val left = ArrayList<InkPoint>(points.size * 2)
    val right = ArrayList<InkPoint>(points.size)

    points.forEachIndexed { i, point ->
        val before = points[maxOf(0, i - 1)]
        val after = points[minOf(points.lastIndex, i + 1)]
        val dx = after.x - before.x
        val dy = after.y - before.y
        val distance = hypot(dx, dy).takeIf { it > 0 } ?: 1.0
        val radius = width(i.toDouble() / points.lastIndex) / 2
        val x = -dy / distance * radius
        val y = dx / distance * radius
        left.add(InkPoint(point.x + x, point.y + y))
        right.add(InkPoint(point.x - x, point.y - y))
    }

    for (i in right.indices.reversed()) left.add(right[i])

    return left
}

internal fun Canvas.ribbon(points: List<InkPoint>, paint: Paint, width: (Double) -> Double) {
    drawPath(polygon(ribbonEdges(points, width)), paint)
    dot(points.first(), width(0.0) / 2, paint)
    dot(points.last(), width(1.0) / 2, paint)
}

internal fun Canvas.dot(center: InkPoint, radius: Double, paint: Paint) {
    drawCircle(center.x.toFloat(), center.y.toFloat(), radius.toFloat(), paint)
}

// Below one pixel, blending each bristle separately lets the paper show through solid ink.
internal class InkLayer(private val canvas: Canvas, private val color: Int) {
    private val paint = fill(color)
    private val imprint = if (canvas.width * BRISTLE_WIDTH < CardPress.WIDTH) Path() else null

    fun draw(path: Path, tint: Int = color) {
        if (imprint == null) {
            paint.color = tint
            canvas.drawPath(path, paint)
        } else {
            imprint.addPath(path)
        }
    }

    fun finish() {
        if (imprint != null) canvas.drawPath(imprint, paint)
    }
}
