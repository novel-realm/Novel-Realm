package com.novelrealm.mobile.core.carddraw.frame

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.core.graphics.withSave
import com.novelrealm.mobile.core.carddraw.press.CardBox
import com.novelrealm.mobile.core.carddraw.stroke.InkPoint
import com.novelrealm.mobile.core.carddraw.stroke.fill
import com.novelrealm.mobile.core.carddraw.stroke.outline
import com.novelrealm.mobile.core.carddraw.stroke.polygon
import com.novelrealm.mobile.core.designsystem.tonal.luminanceOf

private const val BEVEL = 11f
private val LIGHT = intArrayOf(0xFFBDB5A5.toInt(), 0xFFFAF7F0.toInt(), 0xFFFFFDF8.toInt(), 0xFFCBC3B3.toInt())
private val DARK = intArrayOf(0xFF4A443D.toInt(), 0xFFA79D8D.toInt(), 0xFFC2B7A5.toInt(), 0xFF575047.toInt())

internal fun mount(canvas: Canvas, area: CardBox, color: Int, draw: () -> Unit) {
    canvas.paper(color)
    canvas.withSave {
        clipRect(area.left, area.top, area.right, area.bottom)
        draw()
        shadow(area)
    }

    val cut = CardBox(area.left - BEVEL, area.top - BEVEL, area.right + BEVEL, area.bottom + BEVEL)
    val outer = cut.corners()
    val inner = area.corners()
    val shades = if (luminanceOf(color) > 0.3) LIGHT else DARK

    for (index in outer.indices) {
        val next = (index + 1) % outer.size
        val side = listOf(outer[index], outer[next], inner[next], inner[index])
        canvas.drawPath(polygon(side), fill(shades[index]))
    }

    val rim = outline(0x59463C2D, 1.2f)
    canvas.drawRect(cut.left, cut.top, cut.right, cut.bottom, rim)
}

internal fun CardBox.corners() = listOf(
    InkPoint(left.toDouble(), top.toDouble()), InkPoint(right.toDouble(), top.toDouble()),
    InkPoint(right.toDouble(), bottom.toDouble()), InkPoint(left.toDouble(), bottom.toDouble()),
)

private fun Canvas.shadow(area: CardBox) {
    val bottom = area.top + 34f
    val right = area.left + 26f
    val top = LinearGradient(0f, area.top, 0f, bottom, 0x80000000.toInt(), 0, Shader.TileMode.CLAMP)
    val left = LinearGradient(area.left, 0f, right, 0f, 0x66000000, 0, Shader.TileMode.CLAMP)
    val paint = Paint()
    paint.shader = top
    drawRect(area.left, area.top, area.right, bottom, paint)
    paint.shader = left
    drawRect(area.left, area.top, right, area.bottom, paint)
}
