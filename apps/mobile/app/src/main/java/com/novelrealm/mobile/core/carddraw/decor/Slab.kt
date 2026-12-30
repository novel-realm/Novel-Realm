package com.novelrealm.mobile.core.carddraw.decor

import android.graphics.Canvas
import android.graphics.Path
import com.novelrealm.mobile.core.carddraw.press.CardBox
import com.novelrealm.mobile.core.carddraw.stroke.CardRandom
import com.novelrealm.mobile.core.carddraw.stroke.Drift
import com.novelrealm.mobile.core.carddraw.stroke.InkLayer
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

private const val SEED = 7
private const val SLOPE = -0.012
private const val SPACING = 3.4
private const val OVERLAP = 1.5
private const val RADIUS = SPACING * OVERLAP / 2

internal fun slab(canvas: Canvas, area: CardBox, color: Int) {
    val edges = InkEdges()
    val count = (area.height / SPACING).roundToInt().coerceAtLeast(2)
    val ink = InkLayer(canvas, color)
    val path = Path()
    val rise = area.width * SLOPE

    repeat(count) { row ->
        val fraction = row.toDouble() / (count - 1)
        val y = area.top + area.height * fraction
        val stroke = edges.stroke(area, row.toDouble(), fraction)

        stroke.trace(path, y, rise)
        ink.draw(path)
    }

    ink.finish()
}

private const val TAPER_POWER = 6
private const val LEFT_INSET = 6
private const val LEFT_TAPER = 34
private const val RIGHT_INSET = 30
private const val RIGHT_TAPER = 60

private class InkEdges {
    private val random = CardRandom(SEED)

    fun stroke(area: CardBox, row: Double, fraction: Double): InkStroke {
        val taper = (abs(fraction - 0.5) * 2).pow(TAPER_POWER)
        val start = area.left + LEFT_INSET + left(row) + leftDetail(row) + taper * LEFT_TAPER
        val end = area.right - RIGHT_INSET - right(row) - rightDetail(row) - taper * RIGHT_TAPER

        return InkStroke(start, end, random)
    }

    private companion object {
        val left = Ripple(seed = SEED, rows = 13.0, amplitude = 26)
        val leftDetail = Ripple(seed = SEED + 4, rows = 4.2, amplitude = 9)
        val right = Ripple(seed = SEED + 8, rows = 11.0, amplitude = 46)
        val rightDetail = Ripple(seed = SEED + 12, rows = 3.6, amplitude = 20)
    }
}

private class Ripple(seed: Int, rows: Double, private val amplitude: Int) {
    private val drift = Drift(seed, rows)

    operator fun invoke(row: Double): Double = drift(row) * amplitude
}

private const val LEFT_TIP = 14
private const val LEFT_EXTENSION = 60
private const val RIGHT_TIP = 22
private const val RIGHT_EXTENSION = 130
private const val TIP_JITTER = 3
private const val SPATTER_CHANCE = 0.1
private const val SPATTER_GAP = 6
private const val GAP_VARIATION = 30
private const val SPATTER_LENGTH = 14
private const val LENGTH_VARIATION = 46
private const val SPATTER_RADIUS = 1.6f

private class InkStroke(private val start: Double, private val end: Double, random: CardRandom) {
    private val left = start - (LEFT_TIP + random().pow(2) * LEFT_EXTENSION)
    private val right = end + (RIGHT_TIP + random().pow(2) * RIGHT_EXTENSION)
    private val leftOffset = (random() - 0.5) * TIP_JITTER
    private val rightOffset = (random() - 0.5) * TIP_JITTER

    private val drop = if (random() < SPATTER_CHANCE) {
        (right + SPATTER_GAP + random() * GAP_VARIATION).toFloat()
    } else null

    private val length = if (drop != null) (SPATTER_LENGTH + random() * LENGTH_VARIATION).toFloat() else 0f

    fun trace(path: Path, y: Double, rise: Double) {
        val high = y + rise

        path.rewind()
        path.moveTo(left.toFloat(), (y + leftOffset).toFloat())
        path.lineTo(start.toFloat(), (y - RADIUS).toFloat())
        path.lineTo(end.toFloat(), (high - RADIUS).toFloat())
        path.lineTo(right.toFloat(), (high + rightOffset).toFloat())
        path.lineTo(end.toFloat(), (high + RADIUS).toFloat())
        path.lineTo(start.toFloat(), (y + RADIUS).toFloat())
        path.close()

        if (drop != null) {
            path.moveTo(drop, high.toFloat() - SPATTER_RADIUS)
            path.lineTo(drop + length, high.toFloat())
            path.lineTo(drop, high.toFloat() + SPATTER_RADIUS)
            path.close()
        }
    }
}
