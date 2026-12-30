package com.novelrealm.mobile.core.carddraw.ground

import android.graphics.Color
import com.novelrealm.mobile.core.carddraw.press.CardContrast.darkGround
import com.novelrealm.mobile.core.carddraw.press.CardContrast.mix
import com.novelrealm.mobile.core.carddraw.press.CardPalette
import com.novelrealm.mobile.core.data.card.recipe.CardColor
import com.novelrealm.mobile.core.data.card.recipe.CardGround
import com.novelrealm.mobile.core.data.card.recipe.CardLook
import com.novelrealm.mobile.core.designsystem.tonal.contrastRatio
import com.novelrealm.mobile.core.designsystem.tonal.luminanceOf

private const val HEX = 16
private const val PAPER = 0xFFF4F1EA.toInt()
private const val CHALK = 0xFFFAFAF7.toInt()
private const val SLATE = 0xFF262A33.toInt()
private const val NIGHT = 0xFF0B0C11.toInt()
private const val PAPER_INK = 0xFF1D1B1D.toInt()
private const val PRINT = 0xFFEFE8D8.toInt()
private const val PRINT_INK = 0xFF1C1A1A.toInt()
private const val MOUNT = 0xFFECE6DA.toInt()
private const val PHOTO_MIDPOINT = .34
private const val FULL_CONTRAST = 3.6
private const val LIGHT_LIFT = .3f
private const val PAPER_TINT = .4f
private const val BOOK_TINT = .22f

internal class GroundTone(val look: CardLook, val palette: CardPalette) {
    val automatic = look.tint == CardColor.AUTO
    val color = resolve(look.tint) ?: when (look.ground) {
        CardGround.HALF -> mix(palette.pale, PAPER, PAPER_TINT)
        CardGround.ETCHING -> mix(palette.pale, PRINT, .5f)
        CardGround.BOOK -> mix(palette.pale, palette.second, BOOK_TINT)
        else -> palette.deep
    }

    val key = if (automatic) palette.key else color
    val dark = darkGround(color)
    private val lightInk = mix(palette.light, Color.WHITE, LIGHT_LIFT)
    private val darkInk = if (look.tint == CardColor.PAPER) PAPER_INK else palette.dark
    val frame = resolve(look.frameColor)
    val mount = frame ?: MOUNT
    val engraving = frame ?: if (dark) palette.light else mix(palette.dark, PRINT_INK, .5f)

    /** A signature has its own veil. The passage also needs contrast in the shadows of the picture. */
    fun pictureInk(middle: Double, low: Double? = null): Int {
        val dark = middle > PHOTO_MIDPOINT && (low == null || contrastRatio(low, luminanceOf(darkInk)) > FULL_CONTRAST)

        return if (dark) darkInk else lightInk
    }

    fun contrastInk(under: Double): Int =
        if (contrastRatio(under, luminanceOf(lightInk)) > contrastRatio(under, luminanceOf(darkInk))) {
            lightInk
        } else darkInk

    fun resolve(color: CardColor): Int? = palette.tone(color)
}

/** The colour a recipe names, null while the card finds it by itself. */
internal fun CardPalette.tone(color: CardColor): Int? = when (color) {
    CardColor.KEY -> key
    CardColor.SECOND -> second
    CardColor.DEEP -> deep
    CardColor.MID -> mid
    CardColor.PALE -> pale
    CardColor.LIGHT -> light
    CardColor.DARK -> dark
    CardColor.PAPER -> PAPER
    CardColor.CHALK -> CHALK
    CardColor.SLATE -> SLATE
    CardColor.NIGHT -> NIGHT
    else -> if (color.picked) color.value.drop(1).toInt(HEX) or Color.BLACK else null
}
