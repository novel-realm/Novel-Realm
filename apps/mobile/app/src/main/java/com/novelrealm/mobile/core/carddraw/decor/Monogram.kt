package com.novelrealm.mobile.core.carddraw.decor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withRotation
import androidx.core.graphics.withTranslation
import com.novelrealm.mobile.core.carddraw.composition.light.CREAM
import com.novelrealm.mobile.core.carddraw.matter.halfSize
import com.novelrealm.mobile.core.carddraw.press.CardContrast
import com.novelrealm.mobile.core.carddraw.press.CardPress
import com.novelrealm.mobile.core.carddraw.stroke.CardRandom
import com.novelrealm.mobile.core.carddraw.stroke.Drift
import com.novelrealm.mobile.core.carddraw.stroke.InkPoint
import com.novelrealm.mobile.core.carddraw.stroke.fill
import com.novelrealm.mobile.core.carddraw.stroke.polygon
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.pow

internal const val SEAL_SIZE = 122f
private const val SCALE = 4
private const val SAMPLE = 100f
private const val HALF = SEAL_SIZE / 2
private const val MARGIN = SEAL_SIZE * 0.05
private const val LENGTH = SEAL_SIZE - 2 * MARGIN
private const val CORNER = SEAL_SIZE * 0.1
private const val TURN = -0.03
private const val SEED = 5
private const val STEPS = 240
private const val SIDES = 4
private const val DROPS = 183
/** The ink of a seal. */
internal val SealRed = 0xFFA8291F.toInt()

internal class Monogram(title: String, val face: Typeface) {
    val title = title.replaceFirst("The ", "")
    val initial = firstLetter(this.title)
}

internal fun firstLetter(text: String) = if (text.isEmpty()) "" else text.substring(0, text.offsetByCodePoints(0, 1))

internal fun initials(title: String): List<String> {
    val words = title.split(' ').filter { it.isNotEmpty() }
    val capitals = words.filter { it.first() in 'A'..'Z' }

    return capitals.ifEmpty { words }.take(2).map(::firstLetter)
}

/** How a seal meets what it is pressed on: soaked into the paper, laid over it, or with pale letters to stand out. */
internal enum class SealPress { SOAKED, LAID, PALE }

internal fun stamp(canvas: Canvas, origin: PointF, monogram: Monogram, press: SealPress) {
    val size = (SEAL_SIZE * SCALE).toInt()
    val seal = createBitmap(size, size)
    val local = Canvas(seal)
    local.scale(SCALE.toFloat(), SCALE.toFloat())
    local.impression(monogram, press)

    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    if (press == SealPress.SOAKED) {
        // PorterDuff MULTIPLY also multiplies alpha. White makes each cutout leave the paper intact.
        local.drawColor(Color.WHITE, PorterDuff.Mode.DST_OVER)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.MULTIPLY)
    }

    val impression = seal.reduceTo(SEAL_SIZE * canvas.width / CardPress.WIDTH)
    val bounds = RectF(origin.x, origin.y, origin.x + SEAL_SIZE, origin.y + SEAL_SIZE)
    val angle = Math.toDegrees(TURN).toFloat()
    canvas.withRotation(angle, origin.x + HALF, origin.y + HALF) {
        drawBitmap(impression, null, bounds, paint)
    }

    impression.recycle()
}

private fun Bitmap.reduceTo(pixels: Float): Bitmap {
    var current = this

    while (current.width > 2 * pixels && current.width > 1) {
        val next = current.halfSize()
        current.recycle()
        current = next
    }

    return current
}

private fun Canvas.impression(monogram: Monogram, press: SealPress) {
    val shade = CardContrast.mix(SealRed, Color.BLACK, 0.1f)
    val ink = fill(SealRed).apply {
        shader = LinearGradient(0f, 0f, SEAL_SIZE, SEAL_SIZE, SealRed, shade, Shader.TileMode.CLAMP)
    }

    drawPath(polygon(wornEdge()), ink)

    val cut = fill(Color.BLACK).apply {
        typeface = monogram.face
        textSize = SAMPLE
        hinting = Paint.HINTING_OFF
        isSubpixelText = true
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
    }

    val letters = initials(monogram.title)

    // Letters cut out of the ink show what lies under them, as red as the seal there.
    val carved = if (press == SealPress.PALE) pale(cut) else cut

    letters.forEachIndexed { index, letter -> cutLetter(letter, index, letters.size, carved) }

    flecks(cut)
}

private fun pale(cut: Paint) = Paint(cut).apply {
    color = CREAM
    xfermode = null
}

private fun Canvas.cutLetter(letter: String, index: Int, count: Int, paint: Paint) {
    val bounds = Rect()
    paint.getTextBounds(letter, 0, letter.length, bounds)

    if (bounds.isEmpty) return

    val cell = LENGTH * 0.8 / count
    val scaleX = (if (count > 1) cell * 0.88 else LENGTH * 0.66) / bounds.width()
    val scaleY = LENGTH * 0.74 / bounds.height()
    val center = MARGIN + LENGTH * 0.1 + cell * (index + 0.5)
    val width = minOf(scaleX, scaleY * 1.25)
    val height = minOf(scaleY, scaleX * 1.9)

    withTranslation(center.toFloat(), HALF) {
        scale(width.toFloat(), height.toFloat())
        drawText(letter, -bounds.exactCenterX(), -bounds.exactCenterY(), paint)
    }
}

internal fun wornEdge(): List<InkPoint> {
    val broad = Drift(SEED, SEAL_SIZE / 4.0)
    val fine = Drift(SEED + 3, SEAL_SIZE / 14.0)
    val points = List(STEPS + 1) { i ->
        val position = i.toDouble() / STEPS * SIDES
        val along = position % 1 * LENGTH
        val point = when (position.toInt() % SIDES) {
            0 -> InkPoint(MARGIN + along, MARGIN)
            1 -> InkPoint(MARGIN + LENGTH, MARGIN + along)
            2 -> InkPoint(MARGIN + LENGTH - along, MARGIN + LENGTH)
            else -> InkPoint(MARGIN, MARGIN + LENGTH - along)
        }

        val rounded = roundCorner(point)
        val offset = broad(position * LENGTH) * 0.018 * SEAL_SIZE + fine(position * LENGTH) * 0.012 * SEAL_SIZE

        InkPoint(rounded.x + (rounded.x - HALF) / SEAL_SIZE * 2 * offset,
            rounded.y + (rounded.y - HALF) / SEAL_SIZE * 2 * offset)
    }

    return points
}

private fun roundCorner(point: InkPoint): InkPoint {
    val min = MARGIN + CORNER
    val max = MARGIN + LENGTH - CORNER
    val x = point.x.coerceIn(min, max)
    val y = point.y.coerceIn(min, max)
    val dx = point.x - x
    val dy = point.y - y

    if (dx == 0.0 || dy == 0.0) return point

    val distance = hypot(dx, dy)

    return InkPoint(x + dx / distance * CORNER, y + dy / distance * CORNER)
}

private fun Canvas.flecks(paint: Paint) {
    val random = CardRandom(SEED)

    repeat(DROPS) {
        val x = random() * SEAL_SIZE
        val y = random() * SEAL_SIZE
        val distance = maxOf(abs(x / SEAL_SIZE - 0.5), abs(y / SEAL_SIZE - 0.5)) * 2
        val chance = 0.25 + distance * 0.6

        if (random() > chance) return@repeat

        val width = ((0.3 + random().pow(3) * 1.7) * SEAL_SIZE / 90).toFloat()
        val height = ((0.3 + random().pow(3) * 1.1) * SEAL_SIZE / 90).toFloat()
        val angle = Math.toDegrees(random() * 3).toFloat()

        withTranslation(x.toFloat(), y.toFloat()) {
            rotate(angle)
            drawOval(-width, -height, width, height, paint)
        }
    }
}
