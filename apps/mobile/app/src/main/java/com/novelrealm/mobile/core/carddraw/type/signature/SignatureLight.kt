package com.novelrealm.mobile.core.carddraw.type.signature

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import com.novelrealm.mobile.core.carddraw.composition.light.LetterInk
import com.novelrealm.mobile.core.carddraw.composition.light.LightMap
import com.novelrealm.mobile.core.carddraw.composition.light.LightSample
import com.novelrealm.mobile.core.carddraw.composition.light.SHADE
import com.novelrealm.mobile.core.carddraw.composition.light.SHADE_MIX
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

private const val SAMPLE = 440f
private const val SAMPLE_TOP = 44f
private const val ENDS = 60f
private const val STACK = 110f
private const val MONO_SHADE = .6f
private const val HEIGHT = 220f
private const val SOFT_END = 30f
private const val HALF_SHADE_STOP = .4f
private const val FULL_SHADE_STOP = .75f
private const val GAP = 26f
private const val CLEAR = 50f
private const val MAX_OPACITY = .8f
private const val CONTRAST = 4.0
private const val STEP = .04f

internal class SignatureLight(
    private val place: SignaturePlace,
    private val ink: LetterInk,
    light: LightMap,
) {
    private val room = place.room
    private val tone = ink.layer.tone
    private val under = light.under(zone())
    val color = resolve()
    private val inkLevel = luminanceOf(color)
    private val bright = lightInk(inkLevel)
    private val fraction = if (room.ground == CardGround.MONOCHROME) MONO_SHADE else SHADE_MIX
    private val veil = if (bright) mix(under.mean, SHADE, fraction) else Color.WHITE
    private val alpha = if (ink.over && !place.strip) opacity(under) else 0f

    private fun zone(): CardBox {
        val left = if (room.ends) room.margin else place.start(SAMPLE)
        val top = place.y - SAMPLE_TOP
        val width = if (room.ends) room.column else SAMPLE
        val bottom = top + if (room.ends) ENDS else STACK

        return CardBox(left, top, left + width, bottom)
    }

    private fun resolve(): Int {
        val distinct = room.look.decor.window || room.job.strips
        val photo = ink.over || room.ground == CardGround.BOOK
        val chosen = room.look.ink != CardColor.AUTO && ink.ink != ink.automatic

        return when {
            photo && chosen && !distinct -> ink.ink
            photo -> tone.pictureInk(under.middle)
            room.split && (distinct || !chosen) -> tone.contrastInk(under.middle)
            distinct -> tone.contrastInk(luminanceOf(tone.color))
            else -> ink.ink
        }
    }

    private fun opacity(sample: LightSample): Float {
        val bad = if (bright) sample.high else sample.low
        val difference = luminanceOf(veil) - bad
        var alpha = 0f

        while (alpha < MAX_OPACITY && contrastRatio(bad + difference * alpha, inkLevel) < CONTRAST) alpha += STEP

        return alpha
    }

    fun draw(canvas: Canvas) {
        if (alpha == 0f) return

        val text = ink.layer.text
        val inset = room.inset
        val y = place.y

        if (y < text.top) {
            val bottom = minOf(text.top - GAP, y + HEIGHT)

            canvas.drawRect(inset, inset, WIDTH - inset, bottom, shade(bottom, y - SOFT_END))
        } else {
            val end = text.end + GAP
            val top = if (end < y - CLEAR) maxOf(y - HEIGHT, end) else y - HEIGHT

            canvas.drawRect(inset, top, WIDTH - inset, room.height - inset, shade(top, y + SOFT_END))
        }
    }

    private fun shade(start: Float, finish: Float): Paint {
        val full = fade(veil, alpha.toDouble())
        val colors = intArrayOf(fade(veil, 0.0), fade(veil, alpha / 2.0), full, full)
        val stops = floatArrayOf(0f, HALF_SHADE_STOP, FULL_SHADE_STOP, 1f)

        return fill(veil).apply {
            shader = LinearGradient(0f, start, 0f, finish, colors, stops, Shader.TileMode.CLAMP)
        }
    }
}
