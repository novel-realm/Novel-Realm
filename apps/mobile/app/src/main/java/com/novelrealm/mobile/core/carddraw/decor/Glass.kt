package com.novelrealm.mobile.core.carddraw.decor

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.core.graphics.withSave
import com.novelrealm.mobile.core.carddraw.press.CardBox
import com.novelrealm.mobile.core.carddraw.press.CardContrast
import com.novelrealm.mobile.core.carddraw.stroke.fade
import com.novelrealm.mobile.core.carddraw.stroke.outline

private val NAVY = 0xFF04070F.toInt()
private const val HATCH = 26f
private const val ARM = 118f
private const val WEIGHT = 3f
private const val INSET = 14f
private const val ELBOW = 34f
private const val OVERHANG = 78f
private const val HALF_RULE = 2f

internal fun glass(canvas: Canvas, area: CardBox, color: Int) {
    val lit = CardContrast.mix(color, Color.WHITE, 0.45f)
    val edge = outline(fade(lit, 0.13), 2f)
    canvas.pane(area, color)
    canvas.brackets(area, lit)
    canvas.drawRect(area.left, area.top, area.right, area.bottom, edge)

    val left = area.left - OVERHANG
    val right = area.right + OVERHANG
    val clear = fade(lit, 0.0)
    val bright = fade(lit, 0.95)
    val tones = intArrayOf(clear, bright, bright, clear)
    val stops = floatArrayOf(0f, 0.19f, 0.81f, 1f)
    val rule = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(left, 0f, right, 0f, tones, stops, Shader.TileMode.CLAMP)
    }

    canvas.drawRect(left, area.top - HALF_RULE, right, area.top + HALF_RULE, rule)
    canvas.drawRect(left, area.bottom - HALF_RULE, right, area.bottom + HALF_RULE, rule)
}

private fun Canvas.pane(area: CardBox, color: Int) {
    val top = fade(CardContrast.mix(NAVY, color, 0.09f), 0.94)
    val bottom = fade(CardContrast.mix(NAVY, color, 0.2f), 0.84)
    val brush = Paint(Paint.ANTI_ALIAS_FLAG)
    brush.shader = LinearGradient(0f, area.top, 0f, area.bottom, top, bottom, Shader.TileMode.CLAMP)
    drawRect(area.left, area.top, area.right, area.bottom, brush)

    withSave {
        clipRect(area.left, area.top, area.right, area.bottom)

        val lines = outline(fade(color, 0.05), 1f)
        var x = area.left - area.height

        while (x < area.right) {
            drawLine(x, area.bottom, x + area.height, area.top, lines)
            x += HATCH
        }

        val right = area.left + area.width * 0.8f
        val clear = fade(color, 0.0)
        val glow = intArrayOf(clear, fade(color, 0.1), fade(color, 0.02), clear)
        val stops = floatArrayOf(0.2f, 0.32f, 0.36f, 0.5f)
        brush.shader = LinearGradient(area.left, area.top, right, area.bottom, glow, stops, Shader.TileMode.CLAMP)
        drawRect(area.left, area.top, area.right, area.bottom, brush)
    }
}

private fun Canvas.brackets(area: CardBox, lit: Int) {
    val light = fade(lit, 0.95)
    val dim = fade(lit, 0.12)
    val outer = outline(Color.WHITE, WEIGHT)
    val inner = outline(fade(lit, 0.7), 2f)
    val width = ARM * 1.5f

    for (x in listOf(area.left, area.right)) {
        for (y in listOf(area.top, area.bottom)) {
            val dx = if (x == area.left) 1 else -1
            val dy = if (y == area.top) 1 else -1
            val endX = x + dx * width
            val endY = y + dy * ARM
            val left = x + dx * INSET
            val top = y + dy * INSET
            outer.shader = LinearGradient(x, y, endX, y, light, dim, Shader.TileMode.CLAMP)
            drawLine(x - dx * WEIGHT / 2, y, endX, y, outer)
            outer.shader = LinearGradient(x, y, x, endY, light, dim, Shader.TileMode.CLAMP)
            drawLine(x, y - dy * WEIGHT / 2, x, endY, outer)
            drawLine(left, y + dy * ELBOW, left, top, inner)
            drawLine(left - dx, top, x + dx * ELBOW, top, inner)
        }
    }
}
