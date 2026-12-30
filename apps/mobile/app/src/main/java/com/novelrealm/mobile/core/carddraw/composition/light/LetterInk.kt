package com.novelrealm.mobile.core.carddraw.composition.light

import android.graphics.Color
import com.novelrealm.mobile.core.carddraw.ground.GroundLayer
import com.novelrealm.mobile.core.carddraw.press.CardBox
import com.novelrealm.mobile.core.carddraw.press.CardColors
import com.novelrealm.mobile.core.carddraw.press.CardContrast.brushInk
import com.novelrealm.mobile.core.carddraw.press.CardContrast.inkOnMarker
import com.novelrealm.mobile.core.carddraw.press.CardContrast.lightInk
import com.novelrealm.mobile.core.carddraw.press.CardContrast.mix
import com.novelrealm.mobile.core.carddraw.press.CardContrast.multiply
import com.novelrealm.mobile.core.carddraw.press.CardContrast.stripInk
import com.novelrealm.mobile.core.data.card.recipe.CardColor
import com.novelrealm.mobile.core.data.card.recipe.CardDecor
import com.novelrealm.mobile.core.data.card.recipe.CardFrame
import com.novelrealm.mobile.core.data.card.recipe.CardGround
import com.novelrealm.mobile.core.data.card.recipe.CardLook
import com.novelrealm.mobile.core.data.card.recipe.CardPen
import com.novelrealm.mobile.core.designsystem.tonal.contrastRatio
import com.novelrealm.mobile.core.designsystem.tonal.luminanceOf

internal const val STRIP_PAPER = 0xFFF3EADA.toInt()
internal const val PALE_FRAME = 0xFFF4EFE4.toInt()
internal const val CREAM = 0xFFF6F1E6.toInt()
internal const val SHADE = 0xFF04060A.toInt()
internal const val SHADE_MIX = .74f
private const val INKED_STRIP = .5
private const val RELIC_GOLD = 0xFFC79A4E.toInt()
private const val GLASS_BLUE = 0xFF6FB6FF.toInt()
private const val MONO_PIGMENT = .55f
private const val MONO_BLACK = .35f
private const val MIX_MARK = .12f
private const val MINIMUM_DYE = .25f
private const val DYE_STEP = .0075f
private const val READABLE = 3.0
private const val PERCENT = 100f

internal class LetterInk(val layer: GroundLayer, light: LightMap) {
    private val room = layer.room
    private val job = room.job
    private val tone = layer.tone
    private val palette = tone.palette
    private val look = room.look
    private val window = look.decor.window
    val over = room.ground.full && !job.blank
    val body = layer.text.run { CardBox(left, top, right, end) }
    val under = light.under(body)
    /** The share of the light left on the picture once the member has darkened it. */
    private val left = look.dim?.let { luminanceOf(layer.dimmed(under, it)) } ?: 1.0
    val strip = stripColor()
    val automatic = when {
        job.strips -> stripInk(strip, CREAM)
        window -> CREAM
        over -> tone.pictureInk(under.middle * left, under.low * left)
        else -> tone.contrastInk(under.middle)
    }

    val ink = tone.resolve(look.ink) ?: automatic
    val bright = lightInk(luminanceOf(ink))
    private val own = if (if (over) bright else tone.dark) palette.second else palette.key
    private val accent = tone.resolve(look.accent) ?: when (look.decor) {
        CardDecor.RELIC -> RELIC_GOLD
        CardDecor.GLASS -> GLASS_BLUE
        else -> own
    }

    val strength = look.markStrength ?: CardLook.MARK_STRENGTH
    private val picked = tone.resolve(look.mark)
    private val felt = picked ?: if (bright) palette.second else mix(palette.second, palette.key, MIX_MARK)
    /** The highlighter of dark letters, which multiplies what lies under it. */
    val dye = mix(Color.WHITE, felt, MINIMUM_DYE + strength * DYE_STEP)
    private val line = picked ?: own
    /** Dark letters turn pale on a highlighter as dark as they are, and would be lost beside it. */
    val turned = !bright && markerInk() != ink
    private val frame = when {
        look.frame == CardFrame.MOUNT -> tone.mount
        tone.frame != null -> tone.frame
        over -> PALE_FRAME
        window || job.strips -> tone.contrastInk(luminanceOf(tone.color))
        else -> ink
    }

    val colors = CardColors(
        if (look.ground == CardGround.MONOCHROME) tone.key else tone.color,
        ink, accent, felt, line, frame,
    )

    private fun stripColor(): Int {
        val inked = !over && look.ground != CardGround.FADE && luminanceOf(tone.color) > INKED_STRIP
        val paper = if (inked) mix(palette.deep, palette.key, MIX_MARK) else STRIP_PAPER

        return tone.resolve(look.accent) ?: paper
    }

    fun pen(combined: Boolean): Int = when {
        combined && (bright || turned) -> PALE_FRAME
        combined && look.mark == CardColor.AUTO -> palette.key
        else -> line
    }

    fun word(pen: CardPen?): Int = when (pen) {
        CardPen.COLOR -> line
        CardPen.BRUSH -> brushInk(line)
        CardPen.MARKER, CardPen.MARKER_AND_PEN -> markerInk()
        else -> ink
    }

    private fun monoVeil(): Int {
        val base = if (tone.automatic) palette.mid else mix(tone.color, Color.BLACK, MONO_PIGMENT)

        return mix(base, Color.BLACK, MONO_BLACK)
    }

    private fun markerInk(): Int {
        if (!bright) return inkOnDye(ink, if (job.strips) strip else if (over) under.mean else tone.color, dye)

        val behind = when {
            job.strips || window -> palette.deep
            look.ground == CardGround.MONOCHROME && look.dim == null -> monoVeil()
            over -> mix(under.mean, SHADE, SHADE_MIX)
            else -> tone.color
        }

        return inkOnMarker(mix(behind, felt, strength / PERCENT), ink)
    }
}

/** Dark letters keep their [ink] on the highlighter, unless its [dye] on that [ground] turns too dark to read them. */
internal fun inkOnDye(ink: Int, ground: Int, dye: Int): Int {
    val wet = luminanceOf(multiply(ground, dye))
    val contrast = contrastRatio(wet, luminanceOf(ink))

    return if (contrast < READABLE && contrastRatio(wet, luminanceOf(CREAM)) > contrast) CREAM else ink
}
