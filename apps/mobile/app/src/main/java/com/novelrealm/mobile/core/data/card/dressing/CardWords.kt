package com.novelrealm.mobile.core.data.card.dressing

import com.novelrealm.mobile.core.data.card.recipe.CardMark
import com.novelrealm.mobile.core.data.card.recipe.CardPen
import com.novelrealm.mobile.core.data.card.recipe.CardRange
import com.novelrealm.mobile.core.data.card.recipe.CardText
import java.lang.Character.UnicodeScript
import java.text.BreakIterator
import java.util.Locale

private const val TAIL = 3
private const val CLAUSE_ENDS = ".,;:!?…。，、；：！？"
private const val CLINGING = "?!;:»"
private const val OPENING = '«'
private const val HARD_SPACES = "\u00A0\u202F\u2007"
private val UNSPACED = setOf(
    UnicodeScript.HAN, UnicodeScript.HIRAGANA, UnicodeScript.KATAKANA, UnicodeScript.THAI, UnicodeScript.LAO,
    UnicodeScript.KHMER, UnicodeScript.MYANMAR,
)

internal fun CardText.source(passage: String): String = rewrite ?: passage

internal fun CardText.keptIn(passage: String): CardRange? =
    kept?.takeIf { source(passage).covers(it.start, it.end) }

internal fun CardText.shown(passage: String): String {
    val text = source(passage)
    val range = keptIn(passage) ?: return text

    return text.substring(range.start, range.end)
}

internal fun CardText.forPassage(passage: String): CardText {
    val text = source(passage)
    val selection = keptIn(passage)
    val valid = marks.filter { text.covers(it.start, it.end) }

    return if (selection == kept && valid.size == marks.size) this else copy(kept = selection, marks = valid)
}

private fun String.covers(start: Int, end: Int): Boolean =
    start >= 0 && start < end && end <= length && !this[start].isLowSurrogate() && !this[end - 1].isHighSurrogate()

/**
 * The words of [text] as a card sets them and a finger meets them. The marks that French sets apart stay with their
 * word, and a script written without spaces is cut wherever its lines may break.
 */
internal fun cardWords(text: String): List<CardRange> {
    val words = mutableListOf<CardRange>()
    var start = 0

    for (at in 0..text.length) {
        if (at < text.length && !separates(text, at)) continue

        if (at > start) words += pieces(text, start, at)

        start = at + 1
    }

    return words
}

/** The end of the sentence an annotated card marks by itself: its last clause, else its last words. */
internal fun selfMarks(text: String, kept: CardRange? = null): List<CardMark> {
    val words = cardWords(text).filter { kept == null || it.start >= kept.start && it.end <= kept.end }

    if (words.isEmpty()) return emptyList()

    val clause = (words.size - TAIL downTo 1).firstOrNull { text[words[it].end - 1] in CLAUSE_ENDS }
    val first = clause?.plus(1) ?: (words.size - TAIL).coerceAtLeast(0)

    return listOf(CardMark(words[first].start, words.last().end, CardPen.MARKER_AND_PEN))
}

private fun separates(text: String, at: Int): Boolean {
    val space = text[at].isWhitespace() && text[at] !in HARD_SPACES
    val clings = text[at] == ' ' && (text.getOrNull(at + 1) ?: ' ') in CLINGING

    return space && !clings && text.getOrNull(at - 1) != OPENING
}

private fun pieces(text: String, start: Int, end: Int): List<CardRange> {
    val word = text.substring(start, end)

    if (word.codePoints().noneMatch { UnicodeScript.of(it) in UNSPACED }) return listOf(CardRange(start, end))

    val breaks = BreakIterator.getLineInstance(Locale.ROOT).apply { setText(word) }

    return generateSequence(breaks.next()) { breaks.next() }
        .takeWhile { it != BreakIterator.DONE }
        .fold(listOf(CardRange(start, start))) { cut, at -> cut + CardRange(cut.last().end, start + at) }
        .drop(1)
}
