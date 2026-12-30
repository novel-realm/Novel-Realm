package com.novelrealm.mobile.core.carddraw.frame

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.core.graphics.withSave
import com.novelrealm.mobile.core.carddraw.press.CardBox
import com.novelrealm.mobile.core.carddraw.stroke.Drift
import com.novelrealm.mobile.core.carddraw.stroke.InkPoint
import com.novelrealm.mobile.core.carddraw.stroke.fade
import com.novelrealm.mobile.core.carddraw.stroke.fill
import com.novelrealm.mobile.core.carddraw.stroke.ribbon
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private const val RADIUS = 36f
private const val ARC_SEGMENTS = 12
private const val ARC_WIDTH = 5.4
private val WASH = 0xFF0A0C12.toInt()

internal data class PrintColors(val paper: Int, val key: Int)

internal fun etching(canvas: Canvas, area: CardBox, colors: PrintColors, draw: () -> Unit) {
    canvas.paper(colors.paper)

    if (area.height <= 0f) return

    val radius = minOf(RADIUS, area.height / 2, area.width / 2)
    val corners = area.corners()
    val paint = fill(colors.key)

    canvas.withSave {
        clipPath(area.notch(radius))
        draw()
        wash(area)
    }

    corners.forEachIndexed { side, start ->
        val end = corners[(side + 1) % corners.size]
        val border = KeyLine(start, end, radius.toDouble(), side)
        border.draw(canvas, paint)
    }
}

private fun Canvas.wash(area: CardBox) {
    val bottom = area.top + area.height * 0.2f
    val tones = intArrayOf(fade(WASH, 0.8), fade(WASH, 0.42), fade(WASH, 0.0))
    val stops = floatArrayOf(0f, 0.25f, 1f)
    val paint = Paint().apply {
        shader = LinearGradient(0f, area.top, 0f, bottom, tones, stops, Shader.TileMode.CLAMP)
    }

    drawRect(area.left, area.top, area.right, bottom, paint)
}

internal class KeyLine(start: InkPoint, end: InkPoint, radius: Double, side: Int) {
    private val length = hypot(end.x - start.x, end.y - start.y) - 2 * radius
    private val steps = maxOf(1, (length / 9).roundToInt())
    private val lean = Drift(side * 7 + 2, length.coerceAtLeast(1.0) / 3.2)
    private val shake = Drift(side * 5 + 1, 34.0)
    private val pressure = Drift(side * 3 + 9, 60.0)
    private val horizontal = side % 2 == 0
    private val direction = if (side < 2) 1 else -1
    val edge = List(steps + 1) { i ->
        val along = i.toDouble() / steps * length
        val offset = lean(along) * 1.05 + shake(along) * 0.35
        val distance = direction * (along + radius)

        InkPoint(start.x + (if (horizontal) distance else offset), start.y + (if (horizontal) offset else distance))
    }

    val curve = List(ARC_SEGMENTS + 1) { i ->
        val angle = PI + side * PI / 2 - (PI / 2) * i / ARC_SEGMENTS

        InkPoint(end.x + cos(angle) * radius, end.y + sin(angle) * radius)
    }

    fun draw(canvas: Canvas, paint: Paint) {
        if (length > 0) {
            canvas.ribbon(edge, paint) { progress ->
                val width = 5.6 + pressure(progress * length) * 1.1

                width
            }
        }

        canvas.ribbon(curve, paint) { ARC_WIDTH }
    }
}
