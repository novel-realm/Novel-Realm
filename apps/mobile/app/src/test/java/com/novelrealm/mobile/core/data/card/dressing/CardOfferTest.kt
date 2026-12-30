package com.novelrealm.mobile.core.data.card.dressing

import com.novelrealm.mobile.core.data.card.recipe.CardAlign
import com.novelrealm.mobile.core.data.card.recipe.CardDecor
import com.novelrealm.mobile.core.data.card.recipe.CardGround
import com.novelrealm.mobile.core.data.card.recipe.CardLook
import com.novelrealm.mobile.core.data.card.recipe.CardMatter
import com.novelrealm.mobile.core.data.card.recipe.CardPlace
import com.novelrealm.mobile.core.data.card.recipe.CardStyle
import com.novelrealm.mobile.core.data.card.recipe.CardVoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val SENTENCE = "Il remit son chapeau, salua la brume, et traversa la rue sans se retourner."

class CardOfferTest {
    private fun offer(look: CardLook, sentence: String = SENTENCE, limits: CardLimits = CardLimits()) =
        CardOffer(look, sentence, limits)

    @Test
    fun aNovelWithoutACoverIsNoBook() {
        val bare = CardLimits(covered = false)

        assertFalse(CardStyle.BOOK in bare.styles)
        assertFalse(CardGround.BOOK in offer(CardStyle.GREAT_SKY.look, limits = bare).grounds)
        assertTrue(CardGround.BOOK in offer(CardStyle.GREAT_SKY.look).grounds)
        assertEquals(CardGround.COVER, bare.dress(CardStyle.BOOK.look).ground)
    }

    @Test
    fun aVoiceWithoutTheLettersGivesItsPlace() {
        val limits = CardLimits(voices = listOf(CardVoice.ROMAN, CardVoice.MODERN))

        assertEquals(CardVoice.ROMAN, limits.dress(CardStyle.POSTER.look).voice)
        assertEquals(CardAlign.LEFT, limits.dress(CardStyle.POSTER.look).align)
        assertEquals(CardStyle.HALF.look, limits.dress(CardStyle.HALF.look))
    }

    @Test
    fun aCardWithoutAPictureIsOfferedItsOwnGrounds() {
        assertEquals(listOf(CardGround.PLAIN, CardGround.GLOW, CardGround.HORIZON), offer(CardLook()).grounds)
    }

    @Test
    fun aFullPictureHidesTheColourAndTheSheets() {
        val sky = offer(CardStyle.GREAT_SKY.look)

        assertFalse(sky.tinted)
        assertTrue(offer(CardStyle.MONOCHROME.look).tinted)
        assertFalse(CardMatter.PAPER in sky.matters)
        assertTrue(CardMatter.PAPER in offer(CardStyle.HALF.look).matters)
    }

    @Test
    fun theWordsMoveOnlyWhereTheGroundLeavesThemRoom() {
        assertEquals(emptyList<CardPlace>(), offer(CardStyle.ETCHING.look).places)
        assertEquals(emptyList<CardPlace>(), offer(CardStyle.PAGE.look).places)
        assertEquals(3, offer(CardStyle.PAGE.look.copy(ground = CardGround.HALF)).places.size)
        assertEquals(emptyList<CardAlign>(), offer(CardStyle.PAGE.look).aligns)
        assertFalse(CardAlign.WIDE in offer(CardStyle.STRIPS.look).aligns)
    }

    @Test
    fun aDropCapNeedsALongSentence() {
        val look = CardLook(decor = CardDecor.DROP_CAP)

        assertTrue(offer(look).accented)
        assertFalse(offer(look, "Respire, puis tire.").accented)
        assertFalse(CardDecor.DROP_CAP in offer(CardLook(), "Respire, puis tire.").decors)
    }
}
