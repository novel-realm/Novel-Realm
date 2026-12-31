package com.novelrealm.mobile.feature.reader.quote.highlight

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.TextLayoutResult
import com.novelrealm.mobile.feature.reader.quote.kept.KeptQuote
import com.novelrealm.mobile.feature.reader.quote.kept.KeptQuotes

/** Confirmed quotes precede pending ones, whose temporary ids count down from minus one. */
private val savedOrder = compareBy<KeptQuote> { it.id < 0 }.thenBy { it.createdAt }
    .thenBy { if (it.id < 0) -it.id else it.id }

internal class ChapterQuoteLines(private val kept: () -> KeptQuotes) {
    private val byBlock by derivedStateOf {
        val index = mutableMapOf<Int, MutableList<KeptQuote>>()

        for (quote in kept().quotes) {
            for (block in quote.range.start.block..quote.range.end.block) {
                index.getOrPut(block) { mutableListOf() }.add(quote)
            }
        }

        index
    }

    fun inBlock(block: Int): List<KeptQuote> = byBlock[block].orEmpty()

    fun offsets(block: Int, length: Int, selection: IntRange): List<IntRange> {
        val quotes = byBlock[block] ?: return emptyList()
        val card = kept().card
        val hidden = when {
            card == null -> selection
            card.fresh -> IntRange.EMPTY
            else -> card.quote.range.offsetsIn(block, length)
        }

        return visibleRanges(quotes.map { it.range.offsetsIn(block, length) }, hidden)
    }

    fun at(block: Int, local: Offset, layout: TextLayoutResult): KeptQuote? {
        val quotes = byBlock[block] ?: return null
        val line = layout.getLineForVerticalPosition(local.y)
        val pixel = Path().apply { addRect(Rect(local, radius = 0.5f)) }

        return quotes.filter { quote ->
            val offsets = quote.range.offsetsIn(block, layout.layoutInput.text.length)
            val path = layout.selectedLine(line, offsets) ?: return@filter false

            !(path and pixel).isEmpty
        }.minWithOrNull(savedOrder)
    }
}

/** Merge before cutting out the highlight so no other quote draws back over it. */
internal fun visibleRanges(ranges: List<IntRange>, hidden: IntRange): List<IntRange> = buildList<IntRange> {
    for (range in ranges) {
        val prior = lastOrNull()

        if (prior != null && range.first <= prior.last + 1) {
            this[lastIndex] = prior.first..maxOf(prior.last, range.last)
        } else {
            add(range)
        }
    }
}.flatMap { range ->
    if (hidden.isEmpty() || range.last < hidden.first || range.first > hidden.last) listOf(range)
    else listOf(range.first until hidden.first, hidden.last + 1..range.last).filterNot { it.isEmpty() }
}
