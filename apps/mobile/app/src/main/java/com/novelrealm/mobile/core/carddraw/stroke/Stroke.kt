package com.novelrealm.mobile.core.carddraw.stroke

import android.graphics.Canvas
import com.novelrealm.mobile.core.carddraw.press.TypedLine
import com.novelrealm.mobile.core.carddraw.press.TypedRun
import com.novelrealm.mobile.core.carddraw.press.TypedText
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin

private const val UNDERLINE_OFFSET = 0.44
private const val MARKED_OFFSET = 0.5
private const val PEN_THICKNESS = 0.175
private const val MIN_SEGMENTS = 10
private const val SEGMENT_LENGTH = 14
private const val MARGIN_SEGMENTS = 50
private const val MARGIN_THICKNESS = 0.17
private const val CIRCLE_THICKNESS = 0.13
private const val RUN_SEED = 29
private const val RUN_STEP = 11
private const val LINE_SEED = 7
private const val PRESSURE_SEED = 3
private const val PRESSURE_PERIOD = 90.0
private const val SHAKE_SEED = 9
private const val SHAKE_PERIOD = 60.0
private const val BEND_FRACTION = 0.38
private const val HALF_SWEEP = 3.14

internal class Stroke(run: TypedRun, line: TypedLine, val height: Double, val index: Int) {
    val left = run.x0.toDouble()
    val right = run.x1.toDouble()
    val baseline = line.y.toDouble()
    val last = abs(right - line.x1) < 1
}

internal inline fun TypedText.strokes(draw: (Stroke) -> Unit) {
    if (xh <= 0) return

    var index = 0

    for (line in lines) {
        for (run in line.runs) {
            if (run.x1 > run.x0) draw(Stroke(run, line, xh.toDouble(), index++))
        }
    }
}

internal fun pen(canvas: Canvas, text: TypedText, color: Int, seed: Int) =
    text.strokes { canvas.underline(it, color, seed, offset = UNDERLINE_OFFSET) }

internal fun penUnderMarker(canvas: Canvas, text: TypedText, color: Int, seed: Int) =
    text.strokes { canvas.underline(it, color, seed, offset = MARKED_OFFSET) }

private fun Canvas.underline(stroke: Stroke, color: Int, seed: Int, offset: Double) {
    val random = CardRandom(seed * RUN_SEED + stroke.index * RUN_STEP)
    val start = stroke.left + (random() * 0.3 - 0.1) * stroke.height
    val end = stroke.right + (0.1 + random() * 0.5) * stroke.height
    val length = end - start
    val thickness = PEN_THICKNESS * stroke.height
    val slope = (random() - 0.62) * 0.011
    val baseline = stroke.baseline + offset * stroke.height
    val segments = maxOf(MIN_SEGMENTS, (length / SEGMENT_LENGTH).roundToInt())

    val lineSeed = seed * LINE_SEED + stroke.index
    val bend = Drift(lineSeed, length * BEND_FRACTION)
    val shake = Drift(lineSeed + SHAKE_SEED, SHAKE_PERIOD)
    val pressure = Drift(lineSeed + PRESSURE_SEED, PRESSURE_PERIOD)

    val points = List(segments + 1) {
        val fraction = it.toDouble() / segments
        val x = start + length * fraction
        val lift = (bend(x) * 2.1 + shake(x) * 0.5 - sin(fraction * PI)) * thickness * 0.35

        InkPoint(x, baseline + slope * (x - start) + lift)
    }

    ribbon(points, fill(color)) { fraction ->
        thickness * underlinePressure(fraction, pressure, length)
    }
}

private const val PEN_START = 0.03
private const val PEN_LIFT = 0.9
private const val INITIAL_PRESSURE = 0.75
private const val PRESSURE_RISE = 9
private const val LIFT_PRESSURE = 1.02
private const val PRESSURE_FALL = 5.6
private const val PRESSURE_VARIATION = 0.16

private fun underlinePressure(fraction: Double, pressure: Drift, length: Double): Double = when {
    fraction < PEN_START -> INITIAL_PRESSURE + fraction * PRESSURE_RISE
    fraction > PEN_LIFT -> LIFT_PRESSURE - (fraction - PEN_LIFT) * PRESSURE_FALL
    else -> 1 + pressure(fraction * length) * PRESSURE_VARIATION
}

internal fun margin(canvas: Canvas, text: TypedText, x: Float, color: Int) {
    val first = text.lines.firstOrNull { it.runs.isNotEmpty() } ?: return
    val last = text.lines.last { it.runs.isNotEmpty() }
    val height = text.xh.toDouble()
    val top = first.y - 1.5 * height
    val length = last.y + 0.5 * height - top
    val bend = Drift(3, length * 0.6)
    val shake = Drift(7, 46.0)
    val segments = MARGIN_SEGMENTS

    val points = List(segments + 1) {
        val fraction = it.toDouble() / segments
        val y = length * fraction
        val lean = bend(y) * 0.22 + shake(y) * 0.03 - sin(fraction * HALF_SWEEP) * 0.12

        InkPoint(x + lean * height, top + y)
    }

    val thickness = MARGIN_THICKNESS * height

    canvas.ribbon(points, fill(color)) { fraction ->
        val weight = when {
            fraction < 0.04 -> 0.8 + fraction * 5
            fraction > 0.88 -> 1 - (fraction - 0.88) * 6.4
            else -> 1.0
        }

        thickness * weight
    }
}

private const val SWEEP = 6.283 + 0.62
private const val LOOP_SEGMENTS = 90

internal fun circle(canvas: Canvas, text: TypedText, color: Int, seed: Int) {
    val paint = fill(color)
    val thickness = CIRCLE_THICKNESS * text.xh

    text.strokes { stroke ->
        canvas.ribbon(loop(stroke, seed + stroke.index), paint) { fraction ->
            val weight = when {
                fraction < 0.02 -> 0.7
                fraction > 0.93 -> 1 - (fraction - 0.93) * 9
                else -> 1 + 0.28 * sin(fraction * SWEEP + 2.1)
            }

            thickness * weight
        }
    }
}

internal fun loop(stroke: Stroke, seed: Int): List<InkPoint> {
    val height = stroke.height
    val centerX = (stroke.left + stroke.right) / 2 + 0.08 * height
    val centerY = stroke.baseline - 0.5 * height
    val radiusX = (stroke.right - stroke.left) / 2 + 0.7 * height
    val radiusY = 1.5 * height
    val power = 2 / minOf(3.0, 2 + radiusX / radiusY * 0.11)
    val tilt = -(0.018 + CardRandom(seed * 37)() * 0.012)
    val shake = Drift(seed, 1.9)

    fun curve(value: Double) = sign(value) * abs(value).pow(power)

    val points = List(LOOP_SEGMENTS + 1) {
        val fraction = it.toDouble() / LOOP_SEGMENTS
        val angle = -2.25 + SWEEP * fraction
        val opening = 1.07 - 0.16 * fraction
        val x = curve(cos(angle)) * radiusX * (1 + (opening - 1) * 0.28) + shake(angle + 9) * 0.1 * height
        val y = curve(sin(angle)) * radiusY * opening + shake(angle + 3) * 0.07 * height

        InkPoint(centerX + x - y * tilt * 2, centerY + y + x * tilt)
    }

    return points
}
