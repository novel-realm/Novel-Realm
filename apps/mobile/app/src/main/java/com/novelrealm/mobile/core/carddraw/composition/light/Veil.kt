package com.novelrealm.mobile.core.carddraw.composition.light

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import com.novelrealm.mobile.core.carddraw.ground.GroundLayer
import com.novelrealm.mobile.core.carddraw.press.CardBox
import com.novelrealm.mobile.core.carddraw.press.CardContrast.lightInk
import com.novelrealm.mobile.core.carddraw.press.CardContrast.mix
import com.novelrealm.mobile.core.carddraw.press.CardPress.WIDTH
import com.novelrealm.mobile.core.carddraw.stroke.fade
import com.novelrealm.mobile.core.carddraw.stroke.fill
import com.novelrealm.mobile.core.data.card.recipe.CardColor
import com.novelrealm.mobile.core.data.card.recipe.CardGround
import com.novelrealm.mobile.core.designsystem.tonal.contrastRatio
import com.novelrealm.mobile.core.designsystem.tonal.luminanceOf
import kotlin.math.pow

private const val SHADE_BLUE = 0xFF0B0E16.toInt()
private const val PHOTO_MIX = .55f
private const val MONO_MIX = .34f
private const val DIM_SCALE = .0085f
private const val MAX_WASH = .97f
private const val MAX_LIFT = .86f
private const val OPACITY_STEP = .03f
private const val LIGHT_TARGET = 4.5
private const val DARK_TARGET = 4.2
private const val GAMMA = 2.2
private const val EXTENT = .27f
private const val TOP = .3f
private const val FOOT = .74f
private const val BLEED = 10f
private const val STOPS = 24
private const val PAGE_MINIMUM = .3f
private const val PAGE_STRENGTH = .55f
private const val PAGE_INSET = 60f
private const val SMOOTH = 3f

internal class Veil(private val ink: LetterInk) {
    private val room = ink.layer.room
    private val height = room.height
    private val inset = room.inset
    private val whole = CardBox(inset, inset, WIDTH - inset, height - inset)

    fun resolve(map: LightMap): List<Shade> {
        val dim = room.look.dim

        return when {
            !ink.over -> emptyList()
            dim != null -> {
                val sample = if (room.look.decor.window) map.under(whole) else ink.under
                listOf(Shade(whole, true, intArrayOf(ink.layer.dimmed(sample, dim))).on(map))
            }
            room.job.strips || room.look.decor.window -> emptyList()
            else -> automatic(map)
        }
    }

    private fun Shade.on(map: LightMap): Shade = apply { map.canvas?.let(::draw) }

    private fun automatic(map: LightMap): List<Shade> {
        val page = if (room.job.page) page(map) else null
        val under = if (page == null) ink.under else map.under(ink.body)
        val amount = needed(under)

        return listOfNotNull(page, if (amount > 0) wash(under, amount).on(map) else null)
    }

    private fun page(map: LightMap): Shade {
        val sample = map.under(CardBox(room.margin, PAGE_INSET, WIDTH - room.margin, height - PAGE_INSET))

        return flat(sample, maxOf(PAGE_MINIMUM, needed(sample) * PAGE_STRENGTH)).on(map)
    }

    private fun deep(sample: LightSample): Int = ink.layer.deep(sample)

    private fun needed(sample: LightSample): Float = opacity(sample, ink.ink, deep(sample))

    private fun color(sample: LightSample, opacity: Float): Int =
        if (ink.bright) mix(Color.WHITE, deep(sample), opacity) else fade(Color.WHITE, opacity.toDouble())

    private fun flat(sample: LightSample, opacity: Float): Shade =
        Shade(whole, ink.bright, intArrayOf(color(sample, opacity)))

    private fun wash(sample: LightSample, amount: Float): Shade {
        val extent = height * EXTENT
        val top = ink.body.top - BLEED
        val bottom = ink.body.bottom + BLEED
        val atTop = top < height * TOP
        val atFoot = bottom > height * FOOT
        val start = if (atTop) 0f else maxOf(0f, top - extent)
        val end = if (atFoot) height else minOf(height, bottom + extent)
        val colors = IntArray(STOPS + 1) { index ->
            val y = start + (end - start) * index / STOPS
            val rising = if (atTop) 1f else (y - top + extent) / extent
            val falling = if (atFoot) 1f else (bottom + extent - y) / extent
            val t = minOf(rising, falling).coerceIn(0f, 1f)

            color(sample, amount * t * t * (SMOOTH - 2 * t))
        }

        return Shade(whole, ink.bright, colors, start, end)
    }
}

/** What a picture is multiplied by when the member darkens it by [dim], whatever the colour of the letters. */
internal fun GroundLayer.dimmed(sample: LightSample, dim: Int): Int = mix(Color.WHITE, deep(sample), dim * DIM_SCALE)

private fun GroundLayer.deep(sample: LightSample): Int {
    if (room.ground != CardGround.MONOCHROME) return mix(sample.mean, SHADE_BLUE, PHOTO_MIX)

    val key = if (room.look.tint == CardColor.AUTO) room.job.pictures.novel.key else tone.color

    return mix(key, SHADE_BLUE, MONO_MIX)
}

internal class Shade(
    private val zone: CardBox,
    private val multiply: Boolean,
    private val colors: IntArray,
    private val start: Float = zone.top,
    private val end: Float = zone.bottom,
) {
    fun draw(canvas: Canvas) {
        val paint = fill(if (colors.size == 1) colors.first() else Color.WHITE)

        if (multiply) paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.MULTIPLY)

        if (colors.size > 1) {
            paint.shader = LinearGradient(0f, start, 0f, end, colors, null, Shader.TileMode.CLAMP)
        }

        canvas.drawRect(zone.left, maxOf(start, zone.top), zone.right, minOf(end, zone.bottom), paint)
    }
}

internal fun opacity(sample: LightSample, ink: Int, deep: Int): Float {
    val light = luminanceOf(ink)
    val bright = lightInk(light)
    val limit = if (bright) MAX_WASH else MAX_LIFT
    val target = if (bright) LIGHT_TARGET else DARK_TARGET
    val low = sample.low.pow(1 / GAMMA)
    var fraction = 0f

    while (fraction < limit) {
        val adjusted = if (bright) {
            sample.high * luminanceOf(mix(Color.WHITE, deep, fraction))
        } else {
            (low * (1 - fraction) + fraction).pow(GAMMA)
        }

        if (contrastRatio(adjusted, light) >= target) return fraction

        fraction += OPACITY_STEP
    }

    return limit
}
