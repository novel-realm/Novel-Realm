package com.novelrealm.mobile.feature.reader.quote.highlight

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.novelrealm.mobile.feature.reader.quote.kept.KeptQuote
import com.novelrealm.mobile.feature.reader.quote.kept.KeptQuotes
import com.novelrealm.mobile.feature.reader.quote.selection.QuotePosition
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteRange
import org.junit.Assert.assertEquals
import org.junit.Test

class ChapterQuoteLinesTest {
    private var kept by mutableStateOf(KeptQuotes())
    private val lines = ChapterQuoteLines { kept }
    private val first = KeptQuote(1, "blue sea", QuoteRange.inBlock(0, 2, 10))
    private val second = KeptQuote(2, "sea and sky", QuoteRange.inBlock(0, 7, 18))

    @Test
    fun touchingAndOverlappingRangesDrawOnlyOnceAndSkipTheSelection() {
        val ranges = listOf(2..6, 3..4, 4..9, 10..12, 15..19)

        assertEquals(listOf(2..12, 15..19), visibleRanges(ranges, IntRange.EMPTY))
        assertEquals(listOf(2..4, 8..12, 15..19), visibleRanges(ranges, 5..7))
        assertEquals(listOf(17..19), visibleRanges(ranges, 0..16))
    }

    @Test
    fun aFreshQuoteIsUnderlinedUntilReopenedThenNoQuoteDrawsOverItsHighlight() {
        kept = kept.withPlaced(listOf(second, first)).withCard(first, fresh = true)

        assertEquals(listOf(2..17), lines.offsets(0, 20, 2..9))

        kept = kept.withCard(first, fresh = false)
        assertEquals(listOf(10..17), lines.offsets(0, 20, IntRange.EMPTY))

        kept = kept.withoutCard()
        assertEquals(listOf(2..17), lines.offsets(0, 20, IntRange.EMPTY))
    }

    @Test
    fun everyParagraphFollowsTheRemovalAndRestorationOfOneQuote() {
        val words = listOf("sea", "and", "sky").joinToString("\n\n")
        val across = KeptQuote(3, words, QuoteRange(QuotePosition(0, 7), QuotePosition(2, 3)))
        kept = kept.withQuote(across)

        assertEquals(listOf(7..9), lines.offsets(0, 10, IntRange.EMPTY))
        assertEquals(listOf(0..2), lines.offsets(1, 3, IntRange.EMPTY))
        assertEquals(listOf(0..2), lines.offsets(2, 10, IntRange.EMPTY))

        kept = kept.without(across.id)
        assertEquals(emptyList<IntRange>(), lines.offsets(1, 3, IntRange.EMPTY))

        kept = kept.withRestored(across)
        assertEquals(listOf(0..2), lines.offsets(1, 3, IntRange.EMPTY))
    }
}
