package com.novelrealm.mobile.core.data.card.dressing

import com.novelrealm.mobile.core.data.card.recipe.CardMark
import com.novelrealm.mobile.core.data.card.recipe.CardPen
import com.novelrealm.mobile.core.data.card.recipe.CardRange
import com.novelrealm.mobile.core.data.card.recipe.CardStyle
import com.novelrealm.mobile.core.data.card.recipe.CardText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val PASSAGE = "La mer monte vite sur la jetée du port"

class CardMarkingTest {
    private fun CardText.pen(start: Int, end: Int, pen: CardPen?) =
        penned(CardRange(start, end), pen, worn(PASSAGE, CardStyle.GREAT_SKY.look))

    @Test
    fun aFullCardRefusesOnlyStrokesThatWouldExceedTheLimit() {
        val marks = List(CardText.MAX_MARKS) { CardMark(2 * it, 2 * it + 1) }
        val full = CardText(marks = marks, unmarked = true)
        val end = marks.last().end

        assertEquals(full, full.pen(end + 1, end + 2, CardPen.MARKER))
        assertEquals(full, full.pen(0, 1, CardPen.PEN))
        assertEquals(marks.drop(1), full.pen(0, 1, null).marks)
        assertEquals(marks.drop(1), full.pen(0, 1, CardPen.MARKER).marks)
        assertEquals(marks.drop(2) + CardMark(0, 3), full.pen(0, 3, CardPen.MARKER).marks)
    }

    @Test
    fun theSamePenOverWordsItMarkedClearsThem() {
        val marked = CardText().pen(3, 12, CardPen.MARKER)

        assertEquals(listOf(CardMark(3, 12, CardPen.MARKER)), marked.marks)
        assertEquals(CardText(unmarked = true), marked.pen(7, 12, CardPen.MARKER))
    }

    @Test
    fun aLineKeepsTheColourUnderTheWordsAndAnotherColourReplacesIt() {
        val marked = CardText().pen(3, 12, CardPen.MARKER).pen(3, 6, CardPen.PEN)

        assertEquals(listOf(CardPen.MARKER, CardPen.PEN), marked.marks.map { it.pen })
        assertEquals(listOf(CardPen.PEN, CardPen.BRUSH), marked.pen(3, 12, CardPen.BRUSH).marks.map { it.pen })
    }

    @Test
    fun theEraserTakesEveryMarkItMeets() {
        val marked = CardText().pen(3, 12, CardPen.MARKER).pen(18, 21, CardPen.CIRCLE)

        assertEquals(listOf(CardMark(18, 21, CardPen.CIRCLE)), marked.pen(7, 12, null).marks)
    }

    @Test
    fun theMarksOfTheStyleBelongToTheMemberOnceTouched() {
        val annotated = CardStyle.ANNOTATED.look
        val worn = CardText().worn(PASSAGE, annotated)
        val erased = CardText().penned(CardRange(25, 30), null, worn)

        assertTrue(CardText().selfMarked(annotated))
        assertEquals(emptyList<CardMark>(), erased.worn(PASSAGE, annotated))
        assertEquals(
            listOf(CardPen.PEN, CardPen.MARKER),
            CardText().penned(CardRange(25, 30), CardPen.MARKER, worn).marks.map { it.pen },
        )
    }

    @Test
    fun keepingEveryWordIsNoCut() {
        assertEquals("mer monte", CardText().keeping(CardRange(3, 12), PASSAGE).shown(PASSAGE))
        assertNull(CardText(kept = CardRange(3, 12)).keeping(CardRange(0, PASSAGE.length), PASSAGE).kept)
    }

    @Test
    fun aCorrectionOfAsManyWordsKeepsTheCutAndTheMarks() {
        val text = CardText(CardRange(3, 17), marks = listOf(CardMark(7, 12, CardPen.PEN)))
        val fixed = text.rewritten("  La marée monte  vite sur la jetée du port ", PASSAGE)

        assertEquals("marée monte vite", fixed.shown(PASSAGE))
        assertEquals(listOf(CardMark(9, 14, CardPen.PEN)), fixed.marks)
    }

    @Test
    fun aSentenceOfOtherWordsStartsAfresh() {
        val text = CardText(CardRange(3, 17), marks = listOf(CardMark(7, 12)))

        assertEquals(CardText(rewrite = "La mer dort"), text.rewritten("La mer dort", PASSAGE))
        assertEquals(text, text.rewritten("   ", PASSAGE))
    }

    @Test
    fun theOriginalWordsAreNoCorrection() {
        val fixed = CardText().rewritten("La mare monte vite sur la jetée du port", PASSAGE)

        assertNull(fixed.rewritten(PASSAGE, PASSAGE).rewrite)
        assertEquals(CardText(), fixed.restored())
        assertFalse(CardText(marks = listOf(CardMark(3, 6))).restored().marks.isEmpty())
    }
}
