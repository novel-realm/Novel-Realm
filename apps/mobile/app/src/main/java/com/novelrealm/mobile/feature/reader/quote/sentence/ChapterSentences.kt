package com.novelrealm.mobile.feature.reader.quote.sentence

import com.novelrealm.mobile.feature.reader.quote.selection.QuoteRange
import java.text.BreakIterator
import java.util.Locale
import java.util.regex.Pattern

/** Only paragraphs reached by a selection need an index. A slide can visit the same one many times per frame. */
internal class ChapterSentences(private val blocks: List<String>, language: String) {
    private val iterator by lazy { BreakIterator.getSentenceInstance(Locale.forLanguageTag(language)) }
    private val paragraphs = mutableMapOf<Int, List<IntRange>>()

    fun at(block: Int, offset: Int): QuoteRange? {
        val ranges = paragraphs.getOrPut(block) { split(blocks[block]) }
        val nearest = ranges.nearest(offset) ?: return null

        return QuoteRange.inBlock(block, nearest.first, nearest.last + 1)
    }

    private fun split(text: String): List<IntRange> = buildList {
        iterator.setText(text.forSentenceBreaks())

        var start = iterator.first()
        var end = iterator.next()

        while (end != BreakIterator.DONE) {
            text.trimmed(start until end)?.let(::add)

            start = end
            end = iterator.next()
        }
    }
}

private fun String.trimmed(span: IntRange): IntRange? {
    val first = span.firstOrNull { !this[it].isWhitespace() } ?: return null
    val last = span.reversed().first { !this[it].isWhitespace() }

    return first..last
}

private fun List<IntRange>.nearest(offset: Int): IntRange? {
    val index = binarySearchBy(offset) { it.first }

    if (index >= 0) return this[index]

    val before = getOrNull(-index - 2)
    val after = getOrNull(-index - 1)

    return if (before == null || after != null && after.first - offset < offset - before.last) after else before
}

private const val WORD_JOINER = '\u2060'
private const val PARAGRAPH_SEPARATOR = '\u2029'
private val title = Pattern.compile("""\bMr\.""")
private val dialogueGap = Pattern.compile("""(?<=[.!?…»”’\]])[\p{Zs}\t]+(?=[»”’\]«—–])""")

/**
 * Keep the iterator's UTF-16 offsets in the original text. A title continues into its name, an ellipsis can end
 * a sentence, and the space inside a closing guillemet belongs inside the sentence. A dialogue dash or an opening
 * quote after a stop starts the next sentence even on platforms that treat it as continuation punctuation.
 */
private fun String.forSentenceBreaks(): String {
    val letters = replace('…', '.').toCharArray()
    // Reuse each matcher. Restarting a search at each match copies the paragraph on Android.
    val titles = title.matcher(this)
    val gaps = dialogueGap.matcher(this)

    while (titles.find()) letters[titles.end() - 1] = WORD_JOINER

    while (gaps.find()) {
        val mark = gaps.end()
        val opens = this[mark] in "«—–" || this[mark] == '’' && getOrNull(mark + 1)?.isLetter() == true

        if (opens) letters[mark - 1] = PARAGRAPH_SEPARATOR
        else letters.fill(WORD_JOINER, gaps.start(), mark)
    }

    return letters.concatToString()
}
