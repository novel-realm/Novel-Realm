package com.novelrealm.mobile.core.carddraw.matter

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import com.novelrealm.mobile.core.carddraw.press.CardBox
import com.novelrealm.mobile.core.carddraw.stroke.InkPoint
import com.novelrealm.mobile.core.carddraw.stroke.fade
import kotlin.math.round

private const val TEXT_FADE = 90.0
private const val OVER_TEXT = 0.26
private const val PERCENT = 100.0

internal class FallArea(private val keep: CardBox, val height: Float) {
    fun opacity(x: Double, y: Double): Double {
        val distance = maxOf(maxOf(keep.left - x, x - keep.right), maxOf(keep.top - y, y - keep.bottom))

        return OVER_TEXT + (1 - OVER_TEXT) * distance.coerceIn(0.0, TEXT_FADE) / TEXT_FADE
    }
}

// Recover the recipe's integer percentage before calculating counts and consuming the random stream.
internal fun density(strength: Float): Double = round(strength.coerceIn(0f, 1f) * PERCENT.toFloat()) / PERCENT

internal class Halo(color: Int, center: Double, middle: Double, stop: Float) {
    private val colors = intArrayOf(fade(color, center), fade(color, middle), fade(color, 0.0))
    private val stops = floatArrayOf(0f, stop, 1f)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun draw(canvas: Canvas, point: InkPoint, size: Double) {
        val x = point.x.toFloat()
        val y = point.y.toFloat()
        val radius = size.toFloat()
        paint.shader = RadialGradient(x, y, radius, colors, stops, Shader.TileMode.CLAMP)
        canvas.drawCircle(x, y, radius, paint)
    }
}
