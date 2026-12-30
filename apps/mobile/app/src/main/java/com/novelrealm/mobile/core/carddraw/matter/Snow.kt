package com.novelrealm.mobile.core.carddraw.matter

import android.graphics.Canvas
import androidx.core.graphics.withRotation
import com.novelrealm.mobile.core.carddraw.press.CardPress
import com.novelrealm.mobile.core.carddraw.stroke.CardRandom
import com.novelrealm.mobile.core.carddraw.stroke.Drift
import com.novelrealm.mobile.core.carddraw.stroke.InkPoint
import com.novelrealm.mobile.core.carddraw.stroke.fade
import com.novelrealm.mobile.core.carddraw.stroke.fill
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

private const val SNOW_SEED = 44
private const val LEAN = 1.9
private const val DISTANT_FLAKES = 700
private const val EXTRA_DISTANT = 1500
private const val NEAR_FLAKES = 5
private const val EXTRA_NEAR = 6
private const val FLAKE_ASPECT = 1.5
private const val NEAR_RADIUS = 7
private const val NEAR_VARIATION = 15
private val flurry = Drift(6, 240.0)
private val horizontal = cos(LEAN)
private val vertical = sin(LEAN)

internal fun snow(canvas: Canvas, color: Int, strength: Float, area: FallArea) {
    val amount = density(strength)
    val distant = ceil(DISTANT_FLAKES + amount * EXTRA_DISTANT).toInt()
    val nearby = ceil(NEAR_FLAKES + amount * EXTRA_NEAR).toInt()

    val snow = Snow(canvas, color, area)
    snow.distant(distant)
    snow.nearby(nearby)
}

private class Snow(val canvas: Canvas, val color: Int, val area: FallArea) {
    private val random = CardRandom(SNOW_SEED)

    fun distant(count: Int) {
        val paint = fill(color)

        canvas.withRotation(Math.toDegrees(LEAN).toFloat()) {
            repeat(count) {
                val x = random() * CardPress.WIDTH
                val y = random() * area.height
                val chance = 0.55 + 0.45 * flurry(x * 0.7 + y)

                if (random() > chance) return@repeat

                val size = 0.8 + random().pow(4) * 4
                val radius = size * FLAKE_ASPECT
                val opacity = (0.3 + random() * 0.45) * area.opacity(x, y)
                val cx = x * horizontal + y * vertical
                val cy = y * horizontal - x * vertical
                paint.color = fade(color, opacity)
                drawOval((cx - radius).toFloat(), (cy - size).toFloat(), (cx + radius).toFloat(),
                    (cy + size).toFloat(), paint)
            }
        }
    }

    fun nearby(count: Int) {
        val soft = Halo(color, 0.5, 0.3, 0.4f)

        repeat(count) {
            val x = random() * CardPress.WIDTH
            val y = random() * area.height
            val size = NEAR_RADIUS + random().pow(2) * NEAR_VARIATION

            if (area.opacity(x, y) >= 1) soft.draw(canvas, InkPoint(x, y), size)
        }
    }
}
