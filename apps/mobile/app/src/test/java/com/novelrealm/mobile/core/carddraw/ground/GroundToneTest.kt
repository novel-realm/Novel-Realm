package com.novelrealm.mobile.core.carddraw.ground

import com.novelrealm.mobile.core.carddraw.picture.analysis.PictureSample
import com.novelrealm.mobile.core.carddraw.press.CardPalette
import com.novelrealm.mobile.core.data.card.recipe.CardColor
import com.novelrealm.mobile.core.data.card.recipe.CardGround
import com.novelrealm.mobile.core.data.card.recipe.CardLook
import com.novelrealm.mobile.core.designsystem.tonal.contrastRatio
import com.novelrealm.mobile.core.designsystem.tonal.luminanceOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GroundToneTest {
    private val black = 0xFF000000.toInt()
    private val white = 0xFFFFFFFF.toInt()
    private val palette = CardPalette(
        0xFFC53E20.toInt(), 0xFF9FCFBA.toInt(), black, 0xFF502016.toInt(), white, white, black,
    )

    @Test
    fun aChosenTintAndTheNovelRolesRemainDistinct() {
        val tone = GroundTone(CardLook(tint = CardColor("#24506B")), palette)

        assertEquals(0xFF24506B.toInt(), tone.color)
        assertEquals(palette.key, tone.resolve(CardColor.KEY))
        assertEquals(palette.second, tone.resolve(CardColor.SECOND))
    }

    @Test
    fun paperUsesItsOwnDarkInkAndTheLargerContrastWins() {
        val tone = GroundTone(CardLook(tint = CardColor.PAPER), palette)
        val paper = luminanceOf(tone.color)

        assertEquals(0xFF1D1B1D.toInt(), tone.contrastInk(paper))
        assertEquals(white, tone.contrastInk(0.0))
        assertEquals(21.0, contrastRatio(luminanceOf(white), luminanceOf(black)), .001)
    }

    @Test
    fun onlyThePassageChecksShadowsWhenThePictureIsBrightEnoughForDarkInk() {
        val tone = GroundTone(CardLook(), palette)

        assertEquals(white, tone.pictureInk(.34))
        assertEquals(black, tone.pictureInk(.35))
        assertEquals(white, tone.pictureInk(.35, .1))
        assertEquals(black, tone.pictureInk(.35, .2))
    }

    @Test
    fun everyRoleOfARecipeHasItsColourAndTheAutomaticOneHasNone() {
        assertEquals(palette.light, palette.tone(CardColor.LIGHT))
        assertEquals(palette.dark, palette.tone(CardColor.DARK))
        assertEquals(palette.deep, palette.tone(CardColor.DEEP))
        assertEquals(0xFF24506B.toInt(), palette.tone(CardColor("#24506B")))
        assertNull(palette.tone(CardColor.AUTO))
    }

    @Test
    fun monochromePreservesTheOrderOfLightFromBlackToWhite() {
        val pixels = IntArray(256) { black or (it * 0x010101) }
        val tone = GroundTone(CardLook(ground = CardGround.MONOCHROME), palette)

        Monochrome(tone).tint(PictureSample(256, 1, pixels))

        assertTrue(luminanceOf(pixels.first()) < luminanceOf(pixels.last()))
        assertTrue(pixels.asList().zipWithNext().all { (a, b) -> luminanceOf(a) <= luminanceOf(b) })
    }
}
