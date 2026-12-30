package com.novelrealm.mobile.core.carddraw.matter

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import com.novelrealm.mobile.core.carddraw.press.CardContrast
import com.novelrealm.mobile.core.carddraw.press.CardPress
import com.novelrealm.mobile.core.carddraw.stroke.CardRandom
import com.novelrealm.mobile.core.carddraw.stroke.Drift
import com.novelrealm.mobile.core.carddraw.stroke.InkPoint
import com.novelrealm.mobile.core.carddraw.stroke.dot
import com.novelrealm.mobile.core.carddraw.stroke.fade
import com.novelrealm.mobile.core.carddraw.stroke.fill
import java.lang.ref.SoftReference
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.roundToInt

private const val SKY_SEED = 31
private const val FAINT_ATTEMPTS = 1500
private const val EXTRA_ATTEMPTS = 2600
private const val BRIGHT = 6
private const val BRIGHT_INSET = 60
private const val HALO_RADIUS = 5
private const val CORE_RADIUS = 0.72
private const val CLOUD_ALPHA = 28
private const val EXTRA_ALPHA = 46
private const val AMBER_INTERVAL = 3
private const val ATTEMPTS = 1024
private const val CLOUD_WIDTH = 90
private const val HAZE = 0xA8B2CE
private val AMBER = 0xFFFFDCB8.toInt()
private val WHITE = 0xFFE8EEFF.toInt()
private val PEACH = 0xFFFFDEBE.toInt()
private val BLUE = 0xFFBED2FF.toInt()
private val PEARL = 0xFFEEF1FA.toInt()

internal fun stars(canvas: Canvas, strength: Float, area: FallArea) {
    val amount = density(strength)
    val bounds = RectF(0f, 0f, CardPress.WIDTH, area.height)
    val cloud = MilkyWay.image(area.height, amount)
    canvas.drawBitmap(cloud, null, bounds, Paint(Paint.FILTER_BITMAP_FLAG))

    val sky = StarField(area)
    val paint = fill(PEARL)
    sky.scatter(amount) { point, radius, color ->
        paint.color = color
        canvas.dot(point, radius, paint)
    }

    val amber = Halo(AMBER, 0.4, 0.09, 0.3f)
    val white = Halo(WHITE, 0.4, 0.09, 0.3f)
    sky.shine { point, radius, color ->
        val halo = if (color == AMBER) amber else white
        val reach = radius * HALO_RADIUS
        val core = radius * CORE_RADIUS
        halo.draw(canvas, point, reach)
        paint.color = color
        canvas.dot(point, core, paint)
    }
}

internal class StarField(private val area: FallArea) {
    private val random = CardRandom(SKY_SEED)

    inline fun scatter(strength: Double, draw: (InkPoint, Double, Int) -> Unit) {
        val count = ceil(FAINT_ATTEMPTS + strength * EXTRA_ATTEMPTS).toInt()

        repeat(count) {
            val x = random() * CardPress.WIDTH
            val y = random() * area.height
            val distance = MilkyWay.distance(x, y)
            val chance = 0.2 + exp(-distance * distance * 0.9) * 0.8

            if (random() > chance) return@repeat

            val mass = random().pow(7)
            val alpha = (0.2 + random() * 0.3 + mass * 0.5) * (0.35 + 0.65 * area.opacity(x, y))
            val color = when {
                random() < 0.16 -> PEACH
                random() < 0.3 -> BLUE
                else -> PEARL
            }

            val radius = 0.62 + mass * 1.9
            draw(InkPoint(x, y), radius, fade(color, alpha))
        }
    }

    fun shine(draw: (InkPoint, Double, Int) -> Unit) {
        var remaining = BRIGHT
        var attempts = 0

        // A full block of words can leave no clear position, even at the edges.
        while (remaining > 0 && attempts++ < ATTEMPTS) {
            val x = BRIGHT_INSET + random() * (CardPress.WIDTH - 2 * BRIGHT_INSET)
            val y = BRIGHT_INSET + random() * (area.height - 2 * BRIGHT_INSET)

            if (area.opacity(x, y) < 1) continue

            val radius = 2 + random().pow(2) * 2.6
            val tint = if (remaining % AMBER_INTERVAL == 0) AMBER else WHITE
            draw(InkPoint(x, y), radius, tint)
            remaining--
        }
    }
}

internal object MilkyWay {
    private val axis = Drift(3, 210.0)
    private val spread = Drift(8, 170.0)
    private val dust = Drift(15, 90.0)
    private var cached = SoftReference<Bitmap>(null)
    private var lastStrength = 0.0

    fun distance(x: Double, y: Double): Double {
        val center = 300 + x * 0.46 + axis(x) * 70
        val width = 150 + 40 * spread(x)

        return (y - center) / width
    }

    @Synchronized
    fun image(height: Float, strength: Double): Bitmap {
        val rows = (CLOUD_WIDTH * height / CardPress.WIDTH).roundToInt().coerceAtLeast(1)
        val existing = cached.get()

        if (existing != null && existing.height == rows && strength == lastStrength) return existing

        val pixels = IntArray(CLOUD_WIDTH * rows) {
            val x = (it % CLOUD_WIDTH) * CardPress.WIDTH.toDouble() / CLOUD_WIDTH
            val y = (it / CLOUD_WIDTH) * height.toDouble() / rows
            val alpha = round(light(x, y) * (CLOUD_ALPHA + EXTRA_ALPHA * strength)).toInt()

            (alpha shl CardContrast.ALPHA) or HAZE
        }

        val image = Bitmap.createBitmap(pixels, CLOUD_WIDTH, rows, Bitmap.Config.ARGB_8888)
        cached = SoftReference(image)
        lastStrength = strength

        return image
    }

    private fun light(x: Double, y: Double): Double {
        val distance = distance(x, y)
        val core = exp(-distance * distance * 1.3)
        val offset = (distance + 0.12 + dust(x) * 0.28) / 0.2
        val lane = exp(-offset * offset) * (0.55 + 0.45 * dust(x + 400))
        val brightness = core * (0.72 + 0.28 * spread(x * 1.7 + y)) - lane * 0.5

        return maxOf(0.0, brightness)
    }
}
