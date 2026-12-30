package com.novelrealm.mobile.core.carddraw.decor

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import androidx.core.graphics.withRotation
import com.novelrealm.mobile.core.carddraw.press.CardBox
import com.novelrealm.mobile.core.carddraw.press.CardContrast
import com.novelrealm.mobile.core.carddraw.stroke.InkPoint
import com.novelrealm.mobile.core.carddraw.stroke.fade
import com.novelrealm.mobile.core.carddraw.stroke.fill
import com.novelrealm.mobile.core.carddraw.stroke.outline

private val BLACK = 0xFF0F0E10.toInt()
private val MEDALLION = 0xFF121113.toInt()
private const val OUTER_RADIUS = 18f
private const val INNER_RADIUS = 8f
private const val INSET = 15f
private const val DIAGONAL = 45f
private const val CUTOUT = 9f
private const val DIAMOND = 7f
private const val VINE = 5.0
private const val OFFSET = 22f
private const val RADIUS = 58f
private const val RING = 47f
private const val LETTER = 66f
private const val INNER_WEIGHT = 1.5f
private const val SHADOW_RADIUS = 34f
private const val SHADOW_OFFSET = 16f
private const val SHADOW = 0x8C000000.toInt()

internal fun relic(canvas: Canvas, area: CardBox, color: Int, monogram: Monogram) {
    val background = fill(fade(BLACK, 0.95)).apply { setShadowLayer(SHADOW_RADIUS, 0f, SHADOW_OFFSET, SHADOW) }
    val rim = outline(CardContrast.mix(color, Color.BLACK, 0.35f), 7f)
    val thread = metal(area, color)

    canvas.plate(area, OUTER_RADIUS, background)
    canvas.plate(area, OUTER_RADIUS, rim)
    canvas.plate(area, OUTER_RADIUS, thread)

    val inner = CardBox(area.left + INSET, area.top + INSET, area.right - INSET, area.bottom - INSET)
    val trim = outline(fade(color, 0.34), INNER_WEIGHT)
    canvas.plate(inner, INNER_RADIUS, trim)
    canvas.corner(inner.right, inner.top, color)
    canvas.corner(inner.right, inner.bottom, color)
    canvas.corner(inner.left, inner.bottom, color)
    canvas.ornament(area, color)

    val center = InkPoint(area.left + OFFSET.toDouble(), area.top + OFFSET.toDouble())
    canvas.medallion(center, thread, color, monogram)
}

private fun metal(area: CardBox, color: Int): Paint {
    val stops = floatArrayOf(0f, 0.3f, 0.62f, 1f)
    val colors = intArrayOf(CardContrast.mix(color, Color.WHITE, 0.4f), color,
        CardContrast.mix(color, Color.BLACK, 0.3f), CardContrast.mix(color, Color.WHITE, 0.15f))
    val paint = outline(Color.WHITE, 3f)
    paint.shader = LinearGradient(area.left, area.top, area.right, area.bottom, colors, stops, Shader.TileMode.CLAMP)

    return paint
}

private fun Canvas.plate(area: CardBox, radius: Float, paint: Paint) {
    drawRoundRect(area.left, area.top, area.right, area.bottom, radius, radius, paint)
}

private fun Canvas.corner(x: Float, y: Float, color: Int) {
    withRotation(DIAGONAL, x, y) {
        drawRect(x - CUTOUT, y - CUTOUT, x + CUTOUT, y + CUTOUT, fill(BLACK))
        drawRect(x - DIAMOND, y - DIAMOND, x + DIAMOND, y + DIAMOND, outline(color, 2f))
    }
}

private fun Canvas.ornament(area: CardBox, color: Int) {
    val gold = fill(fade(color, 0.9))
    val upper = Tendril(InkPoint(area.left + 74.0, area.top + 4.0), -0.35, 230.0, 0.8)
    val side = Tendril(InkPoint(area.left + 4.0, area.top + 82.0), 1.95, 200.0, -0.8)
    upper.draw(this, gold, VINE)
    side.draw(this, gold, VINE)
}

private fun Canvas.medallion(center: InkPoint, thread: Paint, color: Int, monogram: Monogram) {
    val x = center.x.toFloat()
    val y = center.y.toFloat()
    val inner = outline(fade(color, 0.5), INNER_WEIGHT)
    thread.strokeWidth = VINE.toFloat()
    drawCircle(x, y, RADIUS, fill(MEDALLION))
    drawCircle(x, y, RADIUS, thread)
    drawCircle(x, y, RING, inner)

    val letter = monogram.initial
    val paint = fill(CardContrast.mix(color, Color.WHITE, 0.25f)).apply {
        typeface = monogram.face
        textSize = LETTER
        hinting = Paint.HINTING_OFF
        isSubpixelText = true
    }

    val bounds = Rect()
    paint.getTextBounds(letter, 0, letter.length, bounds)
    drawText(letter, x - bounds.exactCenterX(), y - bounds.exactCenterY(), paint)
}
