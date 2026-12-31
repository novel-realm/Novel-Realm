package com.novelrealm.mobile.core.data.card.dressing

import com.novelrealm.mobile.core.data.card.recipe.CardLook
import com.novelrealm.mobile.core.data.card.recipe.CardMark
import com.novelrealm.mobile.core.data.card.recipe.CardPen
import com.novelrealm.mobile.core.data.card.recipe.CardRange
import com.novelrealm.mobile.core.data.card.recipe.CardText

private val BLANKS = Regex("[^\\S\\n]+")

/** Whether the style still marks the end of the sentence by itself. */
internal fun CardText.selfMarked(look: CardLook): Boolean = look.selfMarks && !unmarked && marks.isEmpty()

/** The marks the card wears: those a finger made, else those of its style. */
internal fun CardText.worn(passage: String, look: CardLook): List<CardMark> =
    if (selfMarked(look)) selfMarks(source(passage), keptIn(passage)) else marks

/**
 * A finger passed over [range] with [pen], null being the eraser; [worn] are the marks the card wears. The same pen
 * over words it marked clears them, and one that draws a line keeps the colour already under the words.
 */
internal fun CardText.penned(range: CardRange, pen: CardPen?, worn: List<CardMark>): CardText {
    val same = worn.find { it.pen == pen && it.start <= range.start && it.end >= range.end }
    val others = worn.mapNotNull { mark ->
        when {
            mark.end <= range.start || mark.start >= range.end -> mark
            mark == same || pen == null -> null
            else -> mark.under(pen)
        }
    }

    val added = if (pen == null || same != null) emptyList() else listOf(CardMark(range.start, range.end, pen))

    val erasedNothing = pen == null && others.size == worn.size

    if (erasedNothing || others.size + added.size > CardText.MAX_MARKS) return this

    return copy(marks = others + added, unmarked = true)
}

/** The words of [range] alone; all of them is no cut at all. */
internal fun CardText.keeping(range: CardRange, passage: String): CardText {
    val words = cardWords(source(passage))
    val whole = words.isEmpty() || range.start <= words.first().start && range.end >= words.last().end

    return copy(kept = range.takeUnless { whole })
}

/**
 * The sentence corrected as [draft]; an empty one changes nothing. The cut and the marks follow their words as long
 * as there are as many of them.
 */
internal fun CardText.rewritten(draft: String, passage: String): CardText {
    val text = draft.tidied().fitted(CardText.MAX_LENGTH)

    if (text.isEmpty()) return this

    val rewrite = text.takeUnless { it == passage.tidied() }
    val pairs = WordPairs(cardWords(source(passage)), cardWords(rewrite ?: passage))

    return copy(
        kept = kept?.let { pairs.follow(it.start, it.end) },
        rewrite = rewrite,
        marks = marks.mapNotNull { mark ->
            pairs.follow(mark.start, mark.end)?.let { CardMark(it.start, it.end, mark.pen) }
        },
    )
}

/** The words of a sentence [before] and [after] a correction, one for one while there are as many of them. */
private class WordPairs(private val before: List<CardRange>, private val after: List<CardRange>) {
    fun follow(start: Int, end: Int): CardRange? {
        val first = before.indexOfFirst { it.end > start }
        val last = before.indexOfLast { it.start < end }
        val paired = before.size == after.size && first in 0..last

        return if (paired) CardRange(after[first].start, after[last].end) else null
    }
}

/** The whole passage again, word for word. */
internal fun CardText.restored(): CardText =
    copy(kept = null, rewrite = null, marks = if (rewrite == null) marks else emptyList())

/** The beginning of the text that holds in [max] units, no letter of two cut in half. */
internal fun String.fitted(max: Int): String {
    val end = if (length > max && this[max - 1].isHighSurrogate()) max - 1 else max

    return take(end)
}

private fun CardMark.under(pen: CardPen): CardMark? = when {
    this.pen == CardPen.MARKER_AND_PEN -> copy(pen = if (pen.line) CardPen.MARKER else CardPen.PEN)
    this.pen.line == pen.line -> null
    else -> this
}

private fun String.tidied(): String = trim().replace(BLANKS, " ")
