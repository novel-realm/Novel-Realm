package com.novelrealm.mobile.core.carddraw.stroke

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import androidx.core.graphics.withSave
import androidx.core.graphics.withTranslation
import com.novelrealm.mobile.core.carddraw.press.CardContrast
import com.novelrealm.mobile.core.carddraw.press.TypedText
import kotlin.math.roundToInt

private const val FIRST_PRESS = 0.9
private const val LAST_PRESS = 1.3
private const val SEAM = 0.1
private const val JITTER = 0.12
private const val CENTER = 0.5
private const val EDGE = 0.25
private const val TILT = 0.0065

internal fun lightFelt(canvas: Canvas, text: TypedText, color: Int, strength: Int) {
    val opacity = strength.coerceIn(0, 100) / 100.0
    val paint = fill(fade(color, opacity))

    text.strokes {
        val height = it.height
        val band = listOf(
            InkPoint(it.left - 0.2 * height, it.baseline - 1.5 * height),
            InkPoint(it.right + 0.34 * height, it.baseline - 1.58 * height),
            InkPoint(it.right + 0.26 * height, it.baseline + 0.38 * height),
            InkPoint(it.left - 0.34 * height, it.baseline + 0.46 * height),
        )

        canvas.drawPath(polygon(band), paint)
    }
}

internal fun felt(canvas: Canvas, text: TypedText, color: Int, seed: Int) {
    text.strokes { Marker(it, text, seed).draw(canvas, color) }
}

private class Marker(stroke: Stroke, text: TypedText, seed: Int) {
    private val random = CardRandom(seed * 97 + stroke.index * 31)
    private val unit = stroke.height
    private val left = stroke.left - (0.22 + random() * 0.26) * unit
    private val right = stroke.right + (0.26 + random() * 0.4) * unit
    private val span = span(text)
    private val top = stroke.baseline + span.start
    private val height = span.endInclusive - span.start
    private val lean = height * (0.05 + random() * 0.13)
    private val tilt = (random() - 0.5) * 2 * TILT
    private val upper = Drift(seed * 13 + stroke.index, 9 * unit)
    private val lower = Drift(seed * 17 + stroke.index + 5, 7 * unit)
    private val steps = maxOf(6, ((right - left) / (unit * 0.8)).roundToInt())
    private val radius = 0.16 * unit

    fun draw(canvas: Canvas, color: Int) {
        val edge = CardContrast.mix(Color.WHITE, color, 0.22f)
        val rest = CardContrast.mix(Color.WHITE, color, 0.3f)
        val multiply = PorterDuffXfermode(PorterDuff.Mode.MULTIPLY)
        val paint = fill(CardContrast.mix(Color.WHITE, color, 0.8f)).apply {
            xfermode = multiply
            style = Paint.Style.FILL_AND_STROKE
            strokeJoin = Paint.Join.ROUND
            strokeWidth = (radius * 2).toFloat()
        }

        val undercoat = band(radius)
        canvas.drawPath(undercoat, paint)

        // MULTIPLY preserves transparent pixels. Fill just those pixels when the words move on their own layer.
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OVER)
        canvas.drawPath(undercoat, paint)
        paint.xfermode = multiply

        val bounds = band(0.0)
        val width = right - left
        val overlap = width > 17 * unit

        canvas.withSave {
            clipPath(bounds)
            paint.style = Paint.Style.FILL
            shadeEnd(paint, left, unit * FIRST_PRESS, rest)
            shadeEnd(paint, right, -unit * LAST_PRESS, rest)
            paint.shader = null
            paint.color = edge
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = (unit * SEAM).toFloat()
            drawPath(bounds, paint)

            if (overlap) overprint(this, paint, rest, edge)
        }
    }

    private fun span(text: TypedText): ClosedFloatingPointRange<Double> {
        val high = -1.55 * unit
        val low = high + minOf(1.9 * unit, text.lh * 0.7)
        val letters = text.letters ?: return high..low
        val edge = EDGE * unit + TILT * (right - left)

        return minOf(high, letters.start - edge)..maxOf(low, letters.endInclusive + edge)
    }

    private fun band(inset: Double): Path {
        val points = List(2 * (steps + 1)) { index ->
            val above = index <= steps
            val step = if (above) index else 2 * steps + 1 - index
            val start = if (above) left + lean else left
            val x = start + (right - left - lean * 0.1) * step / steps
            val y = if (above) top + inset else top + height - inset
            val wobble = if (above) upper(x) else lower(x)
            val shift = insetAt(step, inset)

            InkPoint(x + shift, y + (x - left) * tilt + wobble * 0.06 * unit)
        }

        return polygon(points)
    }

    private fun insetAt(step: Int, inset: Double): Double = when (step) {
        0 -> inset
        steps -> -inset
        else -> 0.0
    }

    private fun Canvas.shadeEnd(paint: Paint, x: Double, span: Double, tone: Int) {
        val end = x + span
        val startX = (minOf(x, end) - lean).toFloat()
        val endX = (maxOf(x, end) + lean).toFloat()
        paint.shader = LinearGradient(x.toFloat(), 0f, end.toFloat(), 0f, tone, Color.WHITE, Shader.TileMode.CLAMP)
        drawRect(startX, (top - unit).toFloat(), endX, (top + height + unit).toFloat(), paint)
    }

    private fun overprint(canvas: Canvas, paint: Paint, rest: Int, edge: Int) {
        val x = left + (right - left) * (0.42 + random() * 0.22)
        val end = x + (0.5 + random() * 0.4) * unit
        val stops = floatArrayOf(0f, 0.25f, 1f)
        val pad = 9
        paint.shader = LinearGradient(x.toFloat(), 0f, end.toFloat(), 0f,
            intArrayOf(Color.WHITE, rest, edge), stops, Shader.TileMode.CLAMP)
        paint.color = Color.WHITE
        paint.style = Paint.Style.FILL
        canvas.drawRect(x.toFloat(), (top - pad).toFloat(), end.toFloat(), (top + height + pad).toFloat(), paint)
    }
}

internal fun strip(canvas: Canvas, text: TypedText, color: Int, seed: Int) {
    val shadow = fill(fade(Color.BLACK, 0.28))

    text.strokes { stroke ->
        val random = CardRandom(seed * 41 + stroke.index * 5)
        val height = stroke.height
        val top = stroke.baseline - 1.78 * height
        val bottom = stroke.baseline + 0.72 * height
        val left = stroke.left - (0.42 + random() * 0.16) * height
        val right = stroke.right + (0.42 + random() * 0.2) * height

        fun jitter() = (random() - CENTER) * JITTER * height

        val paper = polygon(listOf(
            InkPoint(left + jitter(), top + jitter()), InkPoint(right + jitter(), top + jitter()),
            InkPoint(right + jitter(), bottom + jitter()), InkPoint(left + jitter(), bottom + jitter()),
        ))

        val tone = if (stroke.index % 2 == 0) color else CardContrast.mix(color, Color.BLACK, 0.025f)
        val dx = (0.06 * height).toFloat()
        val dy = (0.12 * height).toFloat()

        canvas.withTranslation(dx, dy) { drawPath(paper, shadow) }
        canvas.drawPath(paper, fill(tone))
    }
}
