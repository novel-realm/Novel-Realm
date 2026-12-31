package com.novelrealm.mobile.feature.forge.edit

import com.novelrealm.mobile.core.data.card.recipe.CardAlign
import com.novelrealm.mobile.core.data.card.recipe.CardColor
import com.novelrealm.mobile.core.data.card.recipe.CardCredits
import com.novelrealm.mobile.core.data.card.recipe.CardLook
import com.novelrealm.mobile.core.data.card.recipe.CardMark
import com.novelrealm.mobile.core.data.card.recipe.CardMoves
import com.novelrealm.mobile.core.data.card.recipe.CardPen
import com.novelrealm.mobile.core.data.card.recipe.CardPicture
import com.novelrealm.mobile.core.data.card.recipe.CardPlace
import com.novelrealm.mobile.core.data.card.recipe.CardRange
import com.novelrealm.mobile.core.data.card.recipe.CardRatio
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardSignature
import com.novelrealm.mobile.core.data.card.recipe.PictureSource
import com.novelrealm.mobile.core.data.card.store.cards.CardDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CardEditingTest {
    private val base = CardBase("Le monde se tait.")
    private val moved = CardRecipe(moved = CardMoves(textX = 40, textY = 60, creditX = 20, creditY = 30))

    @Test
    fun insertingAnywhereInAFullNoteKeepsTheEndOfTheName() {
        val full = "Il lit et il rit. Ici il lit. Pour Alice"
        val card = CardRecipe(credits = CardCredits(note = full))

        for (at in 0..full.length) {
            val inserted = full.take(at) + "X" + full.drop(at)

            assertEquals(card, card.edited(WordEdit.Note(inserted), base))
        }

        val replacement = full.replace("Alice", "Peter")

        assertEquals(replacement, card.edited(WordEdit.Note(replacement), base).credits.note)
    }

    @Test
    fun choosingAPlaceTakesBackWhatAFingerHadMoved() {
        assertEquals(CardMoves(0, 60, 20, 30), moved.edited(LookEdit.Align(CardAlign.CENTER), base).moved)
        assertEquals(CardMoves(40, 0, 20, 30), moved.edited(LookEdit.Place(CardPlace.TOP), base).moved)
        assertEquals(CardMoves(40, 60, 0, 0), moved.edited(LookEdit.Signature(CardSignature.SEAL), base).moved)
        assertEquals(moved.moved, moved.edited(LookEdit.Tint(CardTint.LETTERS, CardColor.KEY), base).moved)
    }

    @Test
    fun aLineShownOnACardWithoutASignatureBringsOne() {
        val bare = CardRecipe(CardLook(signature = CardSignature.NONE), credits = CardCredits(title = false))

        assertEquals(CardSignature.LEFT, bare.edited(WordEdit.Credit(CreditLine.TITLE), base).look.signature)
        assertEquals(CardSignature.NONE, bare.edited(WordEdit.Credit(CreditLine.CHAPTER), base).look.signature)
    }

    @Test
    fun onlyAStrokeThatLandsOnTheCardRetiresTheMarkingHint() {
        val card = CardRecipe()
        val stroke = WordEdit.Mark(CardRange(3, 8), CardPen.PEN)
        val eraser = stroke.copy(pen = null)
        val empty = card.edited(eraser, base)
        val marked = empty.edited(stroke, base)

        assertEquals(card, empty)
        assertFalse(eraser.drawnOn(empty.words))
        assertFalse(stroke.drawnOn(empty.words))
        assertTrue(stroke.drawnOn(marked.words))
        assertFalse(stroke.drawnOn(marked.edited(stroke, base).words))
    }

    @Test
    fun aPenMarksTheWordsAndTheSamePenClearsThem() {
        val once = CardRecipe().edited(WordEdit.Mark(CardRange(3, 8), CardPen.MARKER), base)
        val twice = once.edited(WordEdit.Mark(CardRange(3, 8), CardPen.MARKER), base)

        assertEquals(listOf(CardMark(3, 8, CardPen.MARKER)), once.words.marks)
        assertTrue(twice.words.marks.isEmpty())
    }

    @Test
    fun aNoteStopsAtTheLengthItsServerKeeps() {
        val full = "a".repeat(CardCredits.MAX_NOTE)
        val card = CardRecipe()

        assertEquals(full, card.edited(WordEdit.Note(full), base).credits.note)
        assertEquals(card, card.edited(WordEdit.Note(full + "extra"), base))
    }

    @Test
    fun thePhotoStaysAtHandWhileTheCardWearsAnotherPicture() {
        val photo = CardPicture(PictureSource.PHOTO)
        val worn = CardDraft(CardRecipe()).edited(SceneEdit.Picture(photo, "sea.webp"), base)
        val covered = worn.edited(SceneEdit.Picture(CardPicture()), base)

        assertEquals("sea.webp", covered.photo)
        assertEquals("sea.webp", covered.edited(SceneEdit.Picture(photo), base).photo)
        assertNull(CardDraft(CardRecipe()).edited(SceneEdit.Picture(CardPicture()), base).photo)
    }

    @Test
    fun repeatedDragsCannotMoveWordsOrCreditsPastThePrintLimits() {
        val first = CardMoves(720, -1150, -640, 1230)
        val card = moved.edited(SceneEdit.Move(first), base)
        val again = card.moved.copy(textX = card.moved.textX + 720, textY = card.moved.textY - 1150,
            creditX = card.moved.creditX - 640, creditY = card.moved.creditY + 1230)

        assertEquals(first, card.moved)
        assertEquals(CardMoves(1080, -1920, -1080, 1920), card.edited(SceneEdit.Move(again), base).moved)
    }

    @Test
    fun convertingASquareToAStoryCannotScaleOffsetsPastThePrintLimits() {
        val card = CardRecipe(ratio = CardRatio.SQUARE, moved = CardMoves(textY = 1200, creditY = -1200))
        val story = card.edited(SceneEdit.Shape(CardRatio.STORY), base)

        assertEquals(CardMoves(textY = 1920, creditY = -1920), story.moved)
    }

    @Test
    fun theSameSeedMixesTheSameCard() {
        val mix = SceneEdit.Mix(12)

        assertEquals(CardRecipe().edited(mix, base), CardRecipe().edited(mix, base))
    }
}
