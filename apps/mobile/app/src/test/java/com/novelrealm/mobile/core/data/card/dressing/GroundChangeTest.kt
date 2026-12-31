package com.novelrealm.mobile.core.data.card.dressing

import com.novelrealm.mobile.core.data.card.recipe.CardColor
import com.novelrealm.mobile.core.data.card.recipe.CardFrame
import com.novelrealm.mobile.core.data.card.recipe.CardGround
import com.novelrealm.mobile.core.data.card.recipe.CardLook
import com.novelrealm.mobile.core.data.card.recipe.CardMatter
import com.novelrealm.mobile.core.data.card.recipe.CardPicture
import com.novelrealm.mobile.core.data.card.recipe.CardPlace
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardStyle
import com.novelrealm.mobile.core.data.card.recipe.PictureSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GroundChangeTest {
    private val page = CardStyle.PAGE.look
    private val annotated = CardStyle.ANNOTATED.look

    @Test
    fun anotherPaintingKeepsManualInkAndTintAndLeavesAutomaticColoursAutomatic() {
        val sky = CardStyle.GREAT_SKY.look
        val painting = CardPicture(PictureSource.PAINTING, "vesuvius")
        val chosen = sky.copy(ink = CardColor("#3CC5C4"), tint = CardColor.PALE)

        for (look in listOf(chosen, sky)) {
            val card = CardRecipe(look, picture = painting.copy(painting = "north-cape"))
            val next = card.picturing(painting, CardGround.HALF, sky)

            assertEquals(look.ink, next.look.ink)
            assertEquals(look.tint, next.look.tint)
            assertEquals(painting, next.picture)
        }
    }

    @Test
    fun whatMakesAStyleStaysOnEveryGround() {
        CardGround.entries.forEach { ground ->
            assertEquals(page.decor, page.onto(ground, page).decor)
            assertEquals(annotated.selfMarks, annotated.onto(ground, annotated).selfMarks)
        }
    }

    @Test
    fun theSheetOfAStyleLeavesUnderAFullPictureAndComesBack() {
        val covered = annotated.onto(CardGround.COVER, annotated)
        val half = covered.onto(CardGround.HALF, annotated)

        assertEquals(CardColor.AUTO to CardMatter.SMOOTH, covered.tint to covered.matter)
        assertEquals(CardColor.PAPER to CardMatter.PAPER, half.tint to half.matter)
        assertEquals(CardColor.AUTO, annotated.onto(CardGround.GLOW, annotated).tint)
        assertEquals(CardColor.PAPER, annotated.onto(CardGround.GLOW, annotated).onto(CardGround.PLAIN, annotated).tint)
    }

    @Test
    fun aColourChosenByHandStaysOnEveryGround() {
        val chosen = annotated.copy(tint = CardColor("#453A6B"))

        CardGround.entries.forEach { assertEquals(chosen.tint, chosen.onto(it, annotated).tint) }
    }

    @Test
    fun anEtchingBringsItsOwnFrameAndGivesTheOneOfTheStyleBack() {
        val framed = page.copy(frame = CardFrame.LINE)
        val etching = framed.onto(CardGround.ETCHING, framed)

        assertEquals(CardFrame.NONE, etching.frame)
        assertEquals(CardFrame.LINE, etching.onto(CardGround.HALF, framed).frame)
    }

    @Test
    fun theWordsGoWhereTheNewGroundPutsThem() {
        val sky = CardStyle.GREAT_SKY.look.copy(place = CardPlace.BOTTOM, split = .4f)

        assertEquals(CardPlace.AUTO, sky.onto(CardGround.FADE, CardStyle.GREAT_SKY.look).place)
        assertNull(sky.onto(CardGround.FADE, CardStyle.GREAT_SKY.look).split)
        assertEquals(CardPlace.MIDDLE, page.onto(CardGround.COVER, page).onto(CardGround.PLAIN, page).place)
    }

    @Test
    fun anotherGroundKeepsTheFramingAndANewPictureStartsAfresh() {
        val card = CardRecipe(CardStyle.GREAT_SKY.look, picture = CardPicture(panX = 10, panY = 90, zoom = 20))
        val photo = CardPicture(PictureSource.PHOTO)

        assertEquals(card.picture, card.onto(CardGround.HALF, card.look).picture)
        assertEquals(photo, card.picturing(photo, CardGround.HALF, card.look).picture)
    }

    @Test
    fun anotherPictureDropsTheColoursChosenForTheLastOne() {
        val sky = CardStyle.GREAT_SKY.look
        val card = CardRecipe(sky.copy(ink = CardColor.DEEP, tint = CardColor.PALE, place = CardPlace.TOP))
        val photo = CardPicture(PictureSource.PHOTO)

        assertEquals(CardRecipe(sky, picture = photo), card.picturing(photo, CardGround.FADE, sky))
    }

    @Test
    fun aCardWithoutAPictureTakesItOnTheLastEffectUsed() {
        val photo = CardPicture(PictureSource.PHOTO)
        val card = CardRecipe(page).picturing(photo, CardGround.FADE, page)

        assertEquals(CardGround.FADE to photo, card.look.ground to card.picture)
        assertEquals(CardLook().ink, card.look.ink)
    }
}
