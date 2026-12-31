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
private val title = Pattern.compile("""\b(?:Mr|Mrs|Ms|Dr|Prof|M)\.""")
private val sentenceGap = Pattern.compile("""(?<=[.!?…»”’\]])[\p{Zs}\t]+""")

/**
 * Keep the iterator's UTF-16 offsets in the original text. A title continues into its name, an ellipsis can end
 * a sentence, and spaces inside a closing guillemet stay inside the sentence. Dialogue can start with a dash
 * or a quote, and a bracketed system message can end without a stop before the narration resumes.
 */
private fun String.forSentenceBreaks(): String {
    val letters = replace('…', '.').toCharArray()
    // Reuse each matcher. Restarting a search at each match copies the paragraph on Android.
    val titles = title.matcher(this)
    val gaps = sentenceGap.matcher(this)

    while (titles.find()) letters[titles.end() - 1] = WORD_JOINER

    while (gaps.find()) {
        val next = getOrNull(gaps.end()) ?: break
        val dialogue = next in "«“‘—–" || next == '’' && getOrNull(gaps.end() + 1)?.isLetter() == true
        val afterWindow = this[gaps.start() - 1] == ']' && (next.isUpperCase() || next == '[')

        if (dialogue || afterWindow) letters[gaps.end() - 1] = PARAGRAPH_SEPARATOR
        else if (next in "»”’]") letters.fill(WORD_JOINER, gaps.start(), gaps.end())
    }

    return letters.concatToString()
}
