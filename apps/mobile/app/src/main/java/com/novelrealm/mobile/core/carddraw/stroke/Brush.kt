package com.novelrealm.mobile.core.carddraw.stroke

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Path
import com.novelrealm.mobile.core.carddraw.press.CardContrast
import com.novelrealm.mobile.core.carddraw.press.TypedText
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

private const val BRISTLES = 46
private const val SEGMENTS = 14
private const val DARK_INTERVAL = 5

internal fun brush(canvas: Canvas, text: TypedText, color: Int, seed: Int) {
    text.strokes { Bristles(it, seed).draw(canvas, color) }
}

private class Bristles(stroke: Stroke, seed: Int) {
    private val unit = stroke.height
    private val height = 2.35 * unit
    private val thickness = height / BRISTLES * 1.35
    private val top = stroke.baseline - 1.68 * unit
    private val bite = if (stroke.last) 1.9 else 0.75
    private val left = stroke.left - 0.75 * unit
    private val right = stroke.right + (if (stroke.last) 2.5 else 1.25) * unit
    private val rise = -0.014 * (right - left)
    private val bend = Drift(seed + stroke.index * 3, (right - left) * 0.45)
    private val random = CardRandom(seed * 71 + stroke.index * 7)
    private val hold = DoubleArray(BRISTLES) { random() }
    private val path = Path()
    private val lower = FloatArray(2 * (SEGMENTS + 1))

    fun draw(canvas: Canvas, color: Int) {
        val ink = InkLayer(canvas, color)

        for (i in hold.indices) {
            val fraction = i.toDouble() / hold.lastIndex
            val edge = abs(fraction - 0.5) * 2
            val clump = hold[i shr 2] * 0.75 + hold[i] * 0.25
            val start = left + (edge * edge * edge + clump * 0.55) * unit
            val end = right - (edge * edge * edge * edge * 0.35 + clump * clump) * bite * unit
            val y = top + height * fraction

            trace(start, end, y, clump)

            val dark = i % DARK_INTERVAL == 0
            val tint = if (dark) Color.BLACK else Color.WHITE
            val shade = if (dark) 0.04 else 0.05
            ink.draw(path, CardContrast.mix(color, tint, (shade * random()).toFloat()))

            val separate = clump < 0.3 && edge < 0.85

            if (separate) ink.draw(flick(end, y + rise))
        }

        ink.finish()
    }

    private fun trace(start: Double, end: Double, y: Double, clump: Double) {
        path.rewind()

        for (i in 0..SEGMENTS) {
            val fraction = i.toDouble() / SEGMENTS
            val x = start + (end - start) * fraction
            val center = y + rise * fraction + bend(x - left) * 0.16 * unit - sin(fraction * PI) * 0.1 * unit
            val taper = if (fraction > 0.8) 1 - (fraction - 0.8) * 2.6 * clump else 1.0
            val radius = thickness * taper * (if (i == 0) 0.6 else 1.0) / 2
            val upper = (center - radius).toFloat()

            if (i == 0) path.moveTo(x.toFloat(), upper) else path.lineTo(x.toFloat(), upper)

            lower[i * 2] = x.toFloat()
            lower[i * 2 + 1] = (center + radius).toFloat()
        }

        for (i in SEGMENTS downTo 0) path.lineTo(lower[i * 2], lower[i * 2 + 1])

        path.close()
    }

    private fun flick(end: Double, y: Double): Path {
        val x = end + (0.15 + random() * 0.5) * unit
        val tip = x + random() * 0.8 * unit
        val points = listOf(InkPoint(x, y - thickness * 0.3), InkPoint(tip, y - thickness * 0.15),
            InkPoint(x, y + thickness * 0.25))

        return polygon(points)
    }
}
