package com.novelrealm.mobile.feature.reader.quote.selection

import com.novelrealm.client.model.CreateQuoteRequest
import com.novelrealm.mobile.core.data.anchor.ChapterAnchors
import com.novelrealm.mobile.core.ui.readertext.isServerWhitespace

internal const val MAX_QUOTE_LENGTH = 500

data class QuotePosition(val block: Int, val offset: Int) : Comparable<QuotePosition> {
    override fun compareTo(other: QuotePosition): Int =
        compareValuesBy(this, other, QuotePosition::block, QuotePosition::offset)
}

enum class QuoteBoundary { START, END }

/** Offsets count UTF-16 units in their respective paragraphs. The ending offset is exclusive. */
data class QuoteRange(val start: QuotePosition, val end: QuotePosition) {

    fun fits(blocks: List<String>): Boolean {
        if (start.block !in blocks.indices || end.block !in blocks.indices) return false

        val first = blocks[start.block]
        val last = blocks[end.block]
        val validStart = start.offset in first.indices && first.isCharacterBoundary(start.offset)
        val validEnd = end.offset in 1..last.length && last.isCharacterBoundary(end.offset)

        return start < end && validStart && validEnd
    }

    fun offsetsIn(block: Int, length: Int): IntRange {
        if (block !in start.block..end.block) return IntRange.EMPTY

        val from = if (block == start.block) start.offset else 0
        val to = if (block == end.block) end.offset else length

        return from until to
    }

    fun textIn(blocks: List<String>): String = buildString {
        for (index in start.block..end.block) {
            if (index > start.block) append(PARAGRAPH_BREAK)

            val offsets = offsetsIn(index, blocks[index].length)
            append(blocks[index], offsets.first, offsets.last + 1)
        }
    }

    fun move(boundary: QuoteBoundary, target: QuotePosition, blocks: List<String>): QuoteRange {
        val text = blocks[target.block]
        val offset = text.selectionOffset(target.offset, boundary)
        val point = target.copy(offset = offset)

        return when (boundary) {
            QuoteBoundary.START -> {
                val lastStart = end.copy(offset = blocks[end.block].offsetByCodePoints(end.offset, -1))
                val next = if (offset == text.length) QuotePosition(target.block + 1, 0) else point
                copy(start = minOf(next, lastStart))
            }
            QuoteBoundary.END -> {
                val firstEnd = start.copy(offset = blocks[start.block].offsetByCodePoints(start.offset, 1))
                val previous = if (offset == 0 && target.block > 0) {
                    QuotePosition(target.block - 1, blocks[target.block - 1].length)
                } else {
                    point
                }

                copy(end = maxOf(previous, firstEnd))
            }
        }
    }

    companion object {
        fun inBlock(block: Int, start: Int, end: Int): QuoteRange =
            QuoteRange(QuotePosition(block, start), QuotePosition(block, end))
    }
}

private fun String.isCharacterBoundary(offset: Int): Boolean =
    offset !in 1 until length || !Character.isSurrogatePair(this[offset - 1], this[offset])

private fun String.selectionOffset(requested: Int, boundary: QuoteBoundary): Int {
    val offset = requested.coerceIn(0, length)

    if (isCharacterBoundary(offset)) return offset

    return if (boundary == QuoteBoundary.START) offset - 1 else offset + 1
}

/**
 * The request that keeps this range as a quote. With the [anchors] of the chapter it also carries what the server keeps
 * of it: the words selected, the anchor of the first paragraph and, over several paragraphs, the hash of the range.
 */
internal fun QuoteRange.toRequest(anchors: ChapterAnchors?): CreateQuoteRequest {
    val offsets = CreateQuoteRequest(
        blockIndex = start.block,
        startOffset = start.offset,
        endOffset = end.offset,
        endBlockIndex = end.block.takeIf { it != start.block },
    )

    if (anchors == null || !fits(anchors.blocks)) return offsets

    val anchor = anchors.anchorAt(start.block)
    val several = end.block != start.block

    return offsets.copy(
        text = quotedText(anchors.blocks).takeIf(::isQuotable),
        textHash = anchor.textHash,
        prevHash = anchor.previousHash,
        nextHash = anchor.nextHash,
        rangeHash = anchors.rangeHashOf(start.block, end.block).takeIf { several },
    )
}

/** The words of the range, its paragraphs apart, without the spaces that open or close the selection. */
internal fun QuoteRange.quotedText(blocks: List<String>): String = textIn(blocks).trim(::isServerWhitespace)

/** The range of [quotedText], so that the line and the highlight of a quote start and stop with its words. */
internal fun QuoteRange.aroundWords(blocks: List<String>): QuoteRange {
    val letters = if (fits(blocks)) lettersIn(blocks) else emptyList()
    val last = letters.lastOrNull() ?: return this

    return QuoteRange(letters.first(), last.copy(offset = last.offset + 1))
}

private fun QuoteRange.lettersIn(blocks: List<String>): List<QuotePosition> =
    (start.block..end.block).flatMap { block ->
        val text = blocks[block]

        offsetsIn(block, text.length).filterNot { isServerWhitespace(text[it]) }.map { QuotePosition(block, it) }
    }

/**
 * Whether the server takes [text] as the words of a quote: not blank, within the limit, and with no control character
 * but the line breaks and tabs. Otherwise the server cuts the words itself from the offsets.
 */
private fun isQuotable(text: String): Boolean = !text.all(::isServerWhitespace) && text.length <= MAX_QUOTE_LENGTH &&
    text.none { it.category == CharCategory.CONTROL && it != '\n' && it != '\t' }

private const val PARAGRAPH_BREAK = "\n\n"
