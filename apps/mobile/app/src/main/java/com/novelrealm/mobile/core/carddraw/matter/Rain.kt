package com.novelrealm.mobile.core.carddraw.matter

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.core.graphics.withSave
import com.novelrealm.mobile.core.carddraw.press.CardPress
import com.novelrealm.mobile.core.carddraw.stroke.CardRandom
import com.novelrealm.mobile.core.carddraw.stroke.Drift
import com.novelrealm.mobile.core.carddraw.stroke.fade
import com.novelrealm.mobile.core.carddraw.stroke.fill
import kotlin.math.tan

private const val RAIN_SEED = 12
private const val CURTAINS = 7
private const val SEGMENTS = 8
private const val SIDE_BLEED = 40.0
private const val END_BLEED = 20.0
private const val START_JITTER = 60
private const val SEED_SCALE = 1000
private const val SPACING_PERIOD = 3.1
private const val LIGHT_SPACING = 1.9
private const val SPACING_REDUCTION = 1.3
private const val SHORT_CHANCE = 0.25
private const val SHORT_FRACTION = 0.25
private const val LONG_FRACTION = 0.7
private const val SHORT_GAP = 4
private const val LONG_GAP = 26
private const val CURTAIN_ALPHA = 0.055
private const val CURTAIN_BLEED = 10f
private const val CURTAIN_SPAN = 1300
private const val CURTAIN_WIDTH = 26
private const val CURTAIN_VARIATION = 90

private class Shower(angle: Double, val gap: Int, val width: Double, val opacity: Double) {
    val slope = tan(angle)
    val spacing = Drift((angle * SEED_SCALE).toInt(), SPACING_PERIOD)
}

private val near = Shower(angle = 0.075, gap = 30, width = 1.7, opacity = 0.5)
private val far = Shower(angle = 0.135, gap = 44, width = 1.4, opacity = 0.38)

internal fun rain(canvas: Canvas, color: Int, strength: Float, area: FallArea) {
    val rain = Rain(canvas, color, density(strength), area)
    rain.shower(near)
    rain.shower(far)
    rain.curtains()
}

private class Rain(val canvas: Canvas, val color: Int, val strength: Double, val area: FallArea) {
    private val random = CardRandom(RAIN_SEED)
    private val paint = fill(color)

    fun shower(layer: Shower) {
        val step = layer.gap * (LIGHT_SPACING - strength * SPACING_REDUCTION)
        val edge = CardPress.WIDTH + area.height * layer.slope + SIDE_BLEED
        var x = -SIDE_BLEED
        var index = 0

        while (x < edge) {
            val spacing = layer.spacing(index.toDouble())
            val variation = 0.35 + 0.75 * (spacing + 1) * (0.6 + random() * 0.8)
            x += step * variation
            index++

            streak(layer, x)
        }
    }

    private fun streak(layer: Shower, x: Double) {
        val end = area.height + END_BLEED
        var top = -END_BLEED - random() * START_JITTER

        while (top < end) {
            val fraction = if (random() < SHORT_CHANCE) SHORT_FRACTION else LONG_FRACTION
            val length = fraction * area.height * (0.7 + random() * 0.6)
            val bottom = minOf(end, top + length)

            for (index in 0 until SEGMENTS) {
                val start = top + (bottom - top) * index / SEGMENTS
                val stop = top + (bottom - top) * (index + 1) / SEGMENTS

                segment(layer, x, start, stop)
            }

            val gap = (if (random() < 0.5) SHORT_GAP else LONG_GAP) * (1 + random())
            top = bottom + gap
        }
    }

    private fun segment(layer: Shower, x: Double, start: Double, stop: Double) {
        val left = x - start * layer.slope
        val right = x - stop * layer.slope
        val alpha = layer.opacity * (0.55 + random() * 0.06) * area.opacity(left, start)
        val thickness = layer.width * (0.8 + random() * 0.4)

        paint.color = fade(color, alpha)
        paint.strokeWidth = thickness.toFloat()
        canvas.drawLine(left.toFloat(), start.toFloat(), right.toFloat(), stop.toFloat(), paint)
    }

    fun curtains() {
        val center = fade(color, CURTAIN_ALPHA * (1 + strength))
        val bands = intArrayOf(fade(color, 0.0), center, fade(color, 0.0))
        val brush = Paint(Paint.ANTI_ALIAS_FLAG)

        canvas.withSave {
            skew(-near.slope.toFloat(), 0f)

            repeat(CURTAINS) {
                val x = random() * CURTAIN_SPAN
                val right = (x + CURTAIN_WIDTH + random() * CURTAIN_VARIATION).toFloat()
                brush.shader = LinearGradient(x.toFloat(), 0f, right, 0f, bands, null, Shader.TileMode.CLAMP)
                drawRect(x.toFloat(), -CURTAIN_BLEED, right, area.height + CURTAIN_BLEED, brush)
            }
        }
    }
}
