package com.novelrealm.mobile.feature.reader.quote.placement

import com.novelrealm.mobile.core.data.anchor.ChapterAnchors
import com.novelrealm.mobile.core.data.anchor.StoredAnchor
import com.novelrealm.mobile.feature.reader.quote.selection.QuotePosition
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuotePlacementTest {
    private val original = ChapterAnchors("A ship\nThe blue sea\nAt dawn")
    private val first = original.anchorAt(1)
    private val anchor = StoredAnchor(1, first.textHash, first.previousHash, first.nextHash)

    @Test
    fun theNeighboursChooseTheRightCopyAndTheLineLeavesTheSelectedSpacesOut() {
        val now = ChapterAnchors("The blue sea\nBirds\n${original.content}")

        assertEquals(QuoteRange.inBlock(3, 4, 8), now.placeQuote(anchor, 3, 9, "blue"))
    }

    @Test
    fun aMovedQuoteSpansTheSameParagraphsOnlyWhileTheirHashAndWordsAgree() {
        val two = anchor.copy(blockCount = 2, rangeHash = original.rangeHashOf(1, 2))
        val now = ChapterAnchors("Birds\n${original.content}")
        val edited = ChapterAnchors("A ship\nThe blue sea\nAt dusk")

        assertEquals(QuoteRange(QuotePosition(2, 4), QuotePosition(3, 2)),
            now.placeQuote(two, 4, 2, "blue sea\n\nAt"))
        assertNull(edited.placeQuote(two, 4, 2, "blue sea\n\nAt"))
        assertNull(now.placeQuote(two, 4, 2, "changed sea\n\nAt"))
        assertNull(now.placeQuote(two.copy(rangeHash = null), 4, 2, "blue sea\n\nAt"))
    }

    @Test
    fun changesBeforeTheQuoteMoveItsOffsetsEvenWhenTheBlockHashDidNotChange() {
        val spaced = ChapterAnchors("A ship\nThe   blue sea\nAt dawn")
        val edited = ChapterAnchors("A ship\nA blue sea\nAt dawn")

        assertEquals(QuoteRange.inBlock(1, 6, 10), spaced.placeQuote(anchor, 4, 8, "blue"))
        assertEquals(QuoteRange.inBlock(1, 2, 6), edited.placeQuote(anchor, 4, 8, "blue"))
    }

    @Test
    fun missingOrAmbiguousWordsAndOrphanedAnchorsLeaveNoLine() {
        val edited = ChapterAnchors("A ship\nBlue blue blue\nAt dawn")

        assertNull(edited.placeQuote(anchor, 4, 8, "blue"))
        assertNull(edited.placeQuote(anchor, 9, 12, "sea"))
        assertNull(ChapterAnchors("blue").placeQuote(anchor, 0, 4, "blue"))
        assertNull(original.placeQuote(anchor.copy(blockCount = Int.MAX_VALUE), 0, 1, "T"))
    }
}
