package com.novelrealm.mobile.feature.reader.quote.placement

import com.novelrealm.client.model.ChapterQuoteResponse
import com.novelrealm.mobile.core.data.anchor.ChapterAnchors
import com.novelrealm.mobile.core.data.anchor.StoredAnchor
import com.novelrealm.mobile.core.data.anchor.paragraph
import com.novelrealm.mobile.feature.reader.quote.kept.KeptQuote
import com.novelrealm.mobile.feature.reader.quote.selection.QuotePosition
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteRange
import com.novelrealm.mobile.feature.reader.quote.selection.aroundWords
import com.novelrealm.mobile.feature.reader.quote.selection.quotedText

internal fun ChapterAnchors.placeQuote(row: ChapterQuoteResponse): KeptQuote? {
    val count = (row.endBlockIndex ?: row.blockIndex) - row.blockIndex + 1
    val anchor = StoredAnchor(row.blockIndex, row.textHash, row.prevHash, row.nextHash, count, row.rangeHash)
    val range = placeQuote(anchor, row.startOffset, row.endOffset, row.quote.quotedText) ?: return null

    return KeptQuote.of(row.quote, range)
}

internal fun ChapterAnchors.placeQuote(anchor: StoredAnchor, start: Int, end: Int, text: String): QuoteRange? {
    val complete = anchor.blockCount == 1 || anchor.rangeHash != null

    val first = if (complete && anchor.blockCount in 1..blocks.size) locate(anchor).paragraph else null

    if (first == null || text.isBlank()) return null

    val last = first + anchor.blockCount - 1
    val stored = QuoteRange(QuotePosition(first, start), QuotePosition(last, end))

    return if (stored.fits(blocks) && stored.quotedText(blocks) == text) stored.aroundWords(blocks)
        else findWords(first, last, text)
}

// The block hash ignores runs of spaces, so offsets can move even in an exact match.
private fun ChapterAnchors.findWords(first: Int, last: Int, text: String): QuoteRange? {
    val block = blocks[first]
    val range = if (first == last) {
        val start = block.indexOf(text)

        if (start < 0 || start != block.lastIndexOf(text)) return null

        QuoteRange.inBlock(first, start, start + text.length)
    } else {
        val start = block.length - text.substringBefore('\n').length
        val end = text.substringAfterLast('\n').length

        QuoteRange(QuotePosition(first, start), QuotePosition(last, end))
    }

    return range.takeIf { it.fits(blocks) && it.quotedText(blocks) == text }
}
