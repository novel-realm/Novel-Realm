package com.novelrealm.mobile.core.data.card.dressing

import com.novelrealm.mobile.core.data.card.recipe.CardAlign
import com.novelrealm.mobile.core.data.card.recipe.CardDecor
import com.novelrealm.mobile.core.data.card.recipe.CardLook
import com.novelrealm.mobile.core.data.card.recipe.CardMark
import com.novelrealm.mobile.core.data.card.recipe.CardMatter
import com.novelrealm.mobile.core.data.card.recipe.CardMoves
import com.novelrealm.mobile.core.data.card.recipe.CardPicture
import com.novelrealm.mobile.core.data.card.recipe.CardPlace
import com.novelrealm.mobile.core.data.card.recipe.CardRatio
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardStyle
import com.novelrealm.mobile.core.data.card.recipe.CardText
import com.novelrealm.mobile.core.data.card.recipe.CardVoice
import com.novelrealm.mobile.core.data.card.recipe.PictureSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CardDressingTest {
    @Test
    fun anotherStyleKeepsTheSentenceTheMarksAndThePictureChosen() {
        val words = CardText(rewrite = "La brume", marks = listOf(CardMark(3, 8)), unmarked = true)
        val photo = CardPicture(PictureSource.PHOTO, panX = 20, zoom = 30)
        val card = CardRecipe(CardStyle.GREAT_SKY.look, picture = photo, words = words, moved = CardMoves(textX = 40))

        val worn = card.wear(CardStyle.HALF.look, painting = "bocklin")

        assertEquals(
            CardRecipe(CardStyle.HALF.look.copy(place = CardPlace.AUTO), picture = card.picture,
                words = words.copy(unmarked = false)),
            worn,
        )
    }

    @Test
    fun thePaintingOfAStyleLeavesWithItUnlessPickedByHand() {
        val worn = CardRecipe(CardStyle.PAGE.look).wear(CardStyle.GREAT_SKY.look, painting = "bocklin")
        val sky = CardStyle.GREAT_SKY.look
        val painting = CardPicture(PictureSource.PAINTING, "bocklin")
        val picked = worn.picturing(painting, sky.ground, sky)

        assertEquals(painting.painting, worn.picture.painting)
        assertEquals(CardPicture(), worn.wear(CardStyle.HALF.look).picture)
        assertEquals(picked.picture, picked.wear(CardStyle.HALF.look, "vesuvius").picture)
        assertEquals("vesuvius", worn.wear(CardStyle.HALF.look, "vesuvius").picture.painting)
    }

    @Test
    fun aPictureAndItsFramingDoNotChangeAKeptStyle() {
        val card = CardRecipe(CardStyle.HALF.look)
        val photo = CardPicture(PictureSource.PHOTO, panX = 35, zoom = 12)
        val page = CardStyle.PAGE.look

        assertTrue(card.still(CardStyle.HALF.look))
        assertFalse(card.copy(look = card.look.copy(bold = true)).still(CardStyle.HALF.look))
        assertTrue(card.picturing(photo, card.look.ground, card.look).still(card.look))
        assertTrue(CardRecipe(page).picturing(photo, card.look.ground, page).still(page))
    }

    @Test
    fun aStyleThatIsAWayToShowThePictureEndsWithItsGround() {
        val half = CardStyle.HALF.look
        val strips = CardStyle.STRIPS.look

        assertFalse(half.onto(CardStyle.ETCHING.look.ground, half).wears(half))
        assertTrue(strips.onto(CardStyle.ETCHING.look.ground, strips).wears(strips))
        assertTrue(half.copy(bold = true).wears(half))
    }

    @Test
    fun aStoryKeepsWhatAFingerMovedAtItsShareOfTheHeight() {
        val card = CardRecipe(moved = CardMoves(textX = 30, textY = 135, creditX = 5, creditY = -270))

        assertEquals(CardMoves(30, 192, 5, -384), card.reshaped(CardRatio.STORY).moved)
    }

    @Test
    fun onlyThePosterVoiceSpeaksInCapitalsOnWideLines() {
        val poster = CardStyle.POSTER.look
        val roman = poster.copy(bold = true, italic = true).voiced(CardVoice.ROMAN)

        assertEquals(poster.copy(voice = CardVoice.ROMAN, capitals = false, align = CardAlign.LEFT), roman)
        assertTrue(roman.voiced(CardVoice.POSTER).capitals)
    }

    @Test
    fun aDecorPutsTheWordsWhereItStands() {
        val look = CardLook(align = CardAlign.CENTER)

        assertEquals(CardPlace.MIDDLE, look.decorated(CardDecor.PAGE, look).place)
        assertEquals(CardPlace.BOTTOM, look.decorated(CardDecor.GLASS, look).place)
        assertEquals(CardAlign.LEFT, look.decorated(CardDecor.DROP_CAP, look).align)
        assertEquals(CardAlign.CENTER, look.decorated(CardDecor.RULE, look).align)
    }

    @Test
    fun theShadeOfAStyleGoesWithItsWindowAndOneSetByHandStays() {
        val style = CardStyle.SYSTEM.look
        val ruled = style.decorated(CardDecor.RULE, style)

        assertNull(ruled.dim)
        assertEquals(style.dim, ruled.decorated(CardDecor.GLASS, style).dim)
        assertEquals(20, style.copy(dim = 20).decorated(CardDecor.RULE, style).dim)
        assertNull(CardLook().decorated(CardDecor.GLASS, CardLook()).dim)
    }

    @Test
    fun theStrengthOfAMatterStaysFromOneToTheNext() {
        val rain = CardLook(matterStrength = 10).textured(CardMatter.RAIN)

        assertEquals(CardLook.MATTER_STRENGTH, rain.matterStrength)
        assertEquals(80, rain.copy(matterStrength = 80).textured(CardMatter.SNOW).matterStrength)
    }
}
