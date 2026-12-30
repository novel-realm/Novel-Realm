package com.novelrealm.mobile.core.data.card.dressing

import com.novelrealm.mobile.core.data.card.recipe.CardMark
import com.novelrealm.mobile.core.data.card.recipe.CardPen
import com.novelrealm.mobile.core.data.card.recipe.CardRange
import org.junit.Assert.assertEquals
import org.junit.Test

class CardWordsTest {
    private fun words(text: String) = cardWords(text).map { text.substring(it.start, it.end) }

    private fun marked(text: String, kept: CardRange? = null) =
        selfMarks(text, kept).map { text.substring(it.start, it.end) }

    @Test
    fun theMarksThatFrenchSetsApartStayWithTheirWord() {
        assertEquals(listOf("« Qui", "va", "là ? »"), words("« Qui va là ? »"))
        assertEquals(listOf("Oui !", "Non."), words("Oui !\n  Non."))
        assertEquals(listOf("dix\u00A0pas", "gut-wrenching"), words("dix\u00A0pas gut-wrenching "))
    }

    @Test
    fun aScriptWithoutSpacesIsCutWhereItsLinesMayBreak() {
        assertEquals(listOf("雾", "认", "识", "他。"), words("雾认识他。"))
    }

    @Test
    fun aStyleMarksTheLastClauseOfASentence() {
        val text = "Il salua la brume, et traversa la rue comme si personne ne pouvait le voir."

        assertEquals(listOf("et traversa la rue comme si personne ne pouvait le voir."), marked(text))
        assertEquals(CardPen.MARKER_AND_PEN, selfMarks(text).single().pen)
    }

    @Test
    fun aSentenceOfOneClauseHasItsLastWordsMarked() {
        assertEquals(listOf("les réverbères éteints."), marked("Il compta les réverbères éteints."))
        assertEquals(listOf("Respire."), marked("Respire."))
        assertEquals(emptyList<CardMark>(), selfMarks(" "))
    }

    @Test
    fun aShortenedSentenceIsMarkedInWhatItKeeps() {
        assertEquals(listOf("salua la brume,"), marked("Il salua la brume, puis partit.", CardRange(0, 18)))
    }
}
