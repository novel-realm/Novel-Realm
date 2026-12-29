package com.novelrealm.mobile.feature.reader.quote.selection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuoteRangeTest {
    private val blocks = listOf("Il pleut.", "Sur la mer.", "Au matin.")
    private val word = QuoteRange.inBlock(1, 4, 6)

    @Test
    fun startsWithOnlyTheChosenWord() {
        assertEquals("la", word.textIn(blocks))
        assertEquals(4 until 6, word.offsetsIn(1, blocks[1].length))
    }

    @Test
    fun draggingTheStartBackwardsIncludesTheEndOfThePreviousParagraph() {
        val range = word.move(QuoteBoundary.START, QuotePosition(0, 3), blocks)

        assertEquals("pleut.\n\nSur la", range.textIn(blocks))
        assertEquals(3 until 9, range.offsetsIn(0, blocks[0].length))
    }

    @Test
    fun draggingTheEndForwardsUsesAnOffsetLocalToTheLastParagraph() {
        val range = word.move(QuoteBoundary.END, QuotePosition(2, 2), blocks)

        assertEquals("la mer.\n\nAu", range.textIn(blocks))
        assertEquals(0 until 2, range.offsetsIn(2, blocks[2].length))
    }

    @Test
    fun includesEveryInteriorParagraphAndBothSeparators() {
        val range = QuoteRange(QuotePosition(0, 3), QuotePosition(2, 2))

        assertEquals(listOf("pleut.", "Sur la mer.", "Au").joinToString("\n\n"), range.textIn(blocks))
        assertEquals(blocks[1].indices, range.offsetsIn(1, blocks[1].length))
    }

    @Test
    fun canShrinkAMultiParagraphRangeBackToOneWord() {
        val extended = word.move(QuoteBoundary.END, QuotePosition(2, 2), blocks)

        assertEquals(word, extended.move(QuoteBoundary.END, word.end, blocks))
    }

    @Test
    fun theStartHandleStopsBeforeTheEndEvenWhenDraggedSeveralBlocksAway() {
        val range = word.move(QuoteBoundary.START, QuotePosition(2, 4), blocks)

        assertEquals("a", range.textIn(blocks))
        assertEquals(word.end, range.end)
    }

    @Test
    fun theEndHandleStopsAfterTheStartEvenWhenDraggedSeveralBlocksAway() {
        val range = word.move(QuoteBoundary.END, QuotePosition(0, 0), blocks)

        assertEquals("l", range.textIn(blocks))
        assertEquals(word.start, range.start)
    }

    @Test
    fun anEndingHandleAtTheStartOfALineBelongsToThePreviousParagraph() {
        val range = word.move(QuoteBoundary.END, QuotePosition(2, 0), blocks)

        assertEquals(QuotePosition(1, blocks[1].length), range.end)
        assertEquals("la mer.", range.textIn(blocks))
    }

    @Test
    fun aStartingHandleAfterTheLastLetterBelongsToTheNextParagraph() {
        val range = word.move(QuoteBoundary.START, QuotePosition(0, blocks[0].length), blocks)

        assertEquals(QuotePosition(1, 0), range.start)
        assertEquals("Sur la", range.textIn(blocks))
    }

    @Test
    fun clampsPointerOffsetsOutsideTheText() {
        assertEquals(QuotePosition(0, 0), word.move(QuoteBoundary.START, QuotePosition(0, -8), blocks).start)
        assertEquals(QuotePosition(2, blocks[2].length), word.move(QuoteBoundary.END, QuotePosition(2, 90), blocks).end)
    }

    @Test
    fun paragraphsOutsideTheSelectionHaveNoHighlight() {
        assertTrue(word.offsetsIn(0, blocks[0].length).isEmpty())
        assertTrue(word.offsetsIn(2, blocks[2].length).isEmpty())
    }

    @Test
    fun aWholeParagraphFromTheThreadCanBeShortenedOnThePage() {
        val whole = QuoteRange.inBlock(1, 0, blocks[1].length)

        assertEquals("Sur la mer.", whole.textIn(blocks))
        assertEquals("Sur", whole.move(QuoteBoundary.END, QuotePosition(1, 3), blocks).textIn(blocks))
    }

    @Test
    fun clampingTheStartPreservesASupplementaryCharacter() {
        val text = listOf("a🌙")
        val range = QuoteRange.inBlock(0, 0, text.single().length)

        assertEquals("🌙", range.move(QuoteBoundary.START, range.end, text).textIn(text))
    }

    @Test
    fun clampingTheEndPreservesASupplementaryCharacter() {
        val text = listOf("🌙a")
        val range = QuoteRange.inBlock(0, 0, text.single().length)

        assertEquals("🌙", range.move(QuoteBoundary.END, range.start, text).textIn(text))
    }

    @Test
    fun draggingIntoASurrogatePairIncludesTheWholeCharacter() {
        val text = listOf("A🌙B")
        val range = QuoteRange.inBlock(0, 0, text.single().length)
        val betweenSurrogates = QuotePosition(0, 2)

        assertEquals("🌙B", range.move(QuoteBoundary.START, betweenSurrogates, text).textIn(text))
        assertEquals("A🌙", range.move(QuoteBoundary.END, betweenSurrogates, text).textIn(text))
    }

    @Test
    fun aRestoredSelectionCannotSplitACharacterAfterTheTextChanges() {
        val range = QuoteRange.inBlock(0, 1, 3)

        assertTrue(range.fits(listOf("abcd")))
        assertFalse(range.fits(listOf("🌙cd")))
        assertFalse(range.fits(listOf("ab🌙")))
    }

    @Test
    fun copyingKeepsTheSpacesAtTheEdgesOfTheSelection() {
        val range = QuoteRange.inBlock(1, 3, 7)

        assertEquals(" la ", range.textIn(blocks))
    }

    @Test
    fun aQuoteStartsAndStopsWithItsWordsWhateverSpacesAndEmptyParagraphsTheHandlesTook() {
        val spaced = listOf("Il pleut. ", " ", " Sur  la mer. ")
        val whole = QuoteRange(QuotePosition(0, 0), QuotePosition(2, spaced[2].length))

        assertEquals(word, QuoteRange.inBlock(1, 3, 7).aroundWords(blocks))
        assertEquals(word, word.aroundWords(blocks))
        assertEquals(QuoteRange(whole.start, QuotePosition(2, spaced[2].length - 1)), whole.aroundWords(spaced))
        assertEquals(QuoteRange.inBlock(2, 1, 4),
            QuoteRange(QuotePosition(0, 9), QuotePosition(2, 6)).aroundWords(spaced))
    }

    @Test
    fun aSelectionOfSpacesOrOfATextThatChangedStaysAsItIs() {
        val space = QuoteRange.inBlock(1, 3, 4)
        val outside = QuoteRange.inBlock(1, 3, 40)

        assertEquals(space, space.aroundWords(blocks))
        assertEquals(outside, outside.aroundWords(blocks))
    }

    @Test
    fun aRestoredSelectionRequiresBothParagraphsAndOffsetsToStillExist() {
        val range = QuoteRange(QuotePosition(0, 3), QuotePosition(2, 2))
        assertTrue(range.fits(blocks))
        assertFalse(range.fits(blocks.take(2)))
        assertFalse(range.fits(listOf("Il", "Sur la mer.", "Au matin.")))
    }
}
