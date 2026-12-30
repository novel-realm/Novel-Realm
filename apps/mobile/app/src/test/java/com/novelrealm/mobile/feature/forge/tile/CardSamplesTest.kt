package com.novelrealm.mobile.feature.forge.tile

import com.novelrealm.mobile.core.data.card.recipe.CardCredits
import com.novelrealm.mobile.core.data.card.recipe.CardDecor
import com.novelrealm.mobile.core.data.card.recipe.CardGround
import com.novelrealm.mobile.core.data.card.recipe.CardLook
import com.novelrealm.mobile.core.data.card.recipe.CardMark
import com.novelrealm.mobile.core.data.card.recipe.CardMatter
import com.novelrealm.mobile.core.data.card.recipe.CardMoves
import com.novelrealm.mobile.core.data.card.recipe.CardPen
import com.novelrealm.mobile.core.data.card.recipe.CardRange
import com.novelrealm.mobile.core.data.card.recipe.CardRatio
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardStyle
import com.novelrealm.mobile.core.data.card.recipe.CardText
import com.novelrealm.mobile.core.data.card.store.cards.CardDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class CardSamplesTest {
    private val worked = CardDraft(
        CardRecipe(
            look = CardLook(style = CardStyle.HALF.id, ground = CardGround.HALF, size = 1.4f),
            ratio = CardRatio.STORY,
            words = CardText(kept = CardRange(0, 8), marks = listOf(CardMark(0, 2, CardPen.MARKER))),
            credits = CardCredits(note = "Encore !"),
            moved = CardMoves(textX = 40),
        ),
    )

    @Test
    fun aTileShowsTheSentenceKeptWithoutWhatWasSetByHand() {
        val sample = worked.sample().recipe

        assertEquals(CardRecipe(worked.recipe.look.copy(size = 1f), CardRatio.PORTRAIT,
            words = CardText(kept = CardRange(0, 8))), sample)
    }

    @Test
    fun theStyleOfSmallWordsKeepsThemSmall() {
        val silent = CardDraft(CardRecipe(CardStyle.SILENCE.look))

        assertEquals(.8f, silent.sample().recipe.look.size, 0f)
    }

    @Test
    fun aDropCapHasTheTileToItself() {
        assertFalse(worked.sample(CardDecor.DROP_CAP).recipe.credits.title)
        assertEquals(worked.recipe.credits.title, worked.sample(CardDecor.PAGE).recipe.credits.title)
    }

    @Test
    fun aMatterThatThePictureWouldHideIsShownOnAColour() {
        assertEquals(CardGround.PLAIN, worked.sample(CardMatter.PAPER).recipe.look.ground)
        assertEquals(CardGround.COVER, worked.sample(CardMatter.RAIN).recipe.look.ground)
    }
}
