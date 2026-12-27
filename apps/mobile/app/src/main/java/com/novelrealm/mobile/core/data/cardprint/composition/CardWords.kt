package com.novelrealm.mobile.core.data.cardprint.composition

import android.content.res.Resources
import androidx.annotation.StringRes
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.data.quotecard.CardLayer
import com.novelrealm.mobile.core.data.quotecard.CardRange
import com.novelrealm.mobile.core.data.quotecard.QuoteCard
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.novel.chapterLine

internal const val ELLIPSIS_BEFORE = "[…] "
internal const val ELLIPSIS_AFTER = " […]"
private val SENTENCE_ENDS = setOf('.', '!', '?', '…', '»', '"', ':', ';')

/**
 * The three blocks of a card. [marks] are highlighted runs and [ghosts] the runs drawn faint, both in [body]; a
 * [placeholder] body stands for an empty rewrite. [detailLayers] names the layer of each line of [details].
 */
internal data class CardWords(
    val body: String,
    val title: String,
    val details: String,
    val marks: List<IntRange> = emptyList(),
    val ghosts: List<IntRange> = emptyList(),
    val placeholder: Boolean = false,
    val detailLayers: List<CardLayer> = listOf(CardLayer.CHAPTER),
    val wordmark: String = "",
) {
    /** Keeps the text and runs for this page and appends the page counter to its details. */
    fun page(range: IntRange, pageLabel: String): CardWords = copy(
        body = body.substring(range),
        details = listOf(details, pageLabel).joinToString("\n"),
        marks = marks.shiftedInto(range),
        ghosts = ghosts.shiftedInto(range),
    )
}

internal class CardWording(private val format: (UiText) -> String) {
    constructor(resources: Resources) : this({ it.resolve(resources) })

    fun text(@StringRes id: Int, vararg args: Any) = format(UiText.Resource(id, args.toList()))

    fun page(current: Int, count: Int) = text(R.string.ui_card_page_label, current, count)

    /** [whole] lays out the whole passage, the words left out of the excerpt faint, as the text tool shows it. */
    fun words(passage: CardPassage, card: QuoteCard, pseudo: String?, whole: Boolean = false): CardWords {
        val rewrite = card.rewrite
        val body = when {
            rewrite != null -> rewritten(rewrite, card.marks.ranges())
            whole -> wholePassage(passage.original, card)
            else -> excerpt(passage.original, card.kept, card.marks)
        }

        val faithful = rewrite == null || passage.original.contains(rewrite.trim())
        val title = if (faithful) passage.novel else text(R.string.ui_card_adapted_label, passage.novel)

        val details = details(passage, card, pseudo)

        return body.copy(title = title, details = details.joinToString("\n") { it.second },
            detailLayers = details.map { it.first }, wordmark = text(R.string.app_name))
    }

    private fun rewritten(body: String, marks: List<IntRange>): CardWords =
        if (body.isBlank()) CardWords(text(R.string.ui_card_placeholder), "", "",
            placeholder = true) else CardWords(body, "", "", marks)

    private fun wholePassage(original: String, card: QuoteCard): CardWords {
        val kept = card.kept?.range(original.length)
        val ghosts = if (kept == null) {
            emptyList()
        } else {
            listOf(0 until kept.first, kept.last + 1 until original.length)
        }

        return CardWords(original, "", "", card.marks.ranges(), ghosts.filterNot(IntRange::isEmpty))
    }

    private fun excerpt(original: String, kept: CardRange?, marks: List<CardRange>): CardWords {
        val range = kept?.range(original.length)?.trimmedIn(original)

        if (range == null || range.isEmpty()) return CardWords(original, "", "", marks.ranges())

        val before = if (startsSentence(original, range.first)) "" else ELLIPSIS_BEFORE
        val after = if (endsSentence(original, range.last + 1)) "" else ELLIPSIS_AFTER
        val shifted = marks.ranges().shiftedInto(range).map { it.first + before.length..it.last + before.length }

        return CardWords(before + original.substring(range) + after, "", "", shifted)
    }

    private fun details(passage: CardPassage, card: QuoteCard, pseudo: String?): List<Pair<CardLayer, String>> {
        val options = card.signature
        val title = passage.chapterTitle.takeIf { options.chapterTitle }.orEmpty().trim()
        val chapter = format(chapterLine(title, passage.sourceNumber))

        return listOfNotNull(
            CardLayer.CHAPTER to chapter,
            passage.author?.takeIf { options.author && it.isNotBlank() }?.let { CardLayer.AUTHOR to it },
            pseudo?.takeIf { options.reader && it.isNotBlank() }?.let { CardLayer.READER to text(
                R.string.ui_card_chosen_by_label, it) },
        )
    }
}

internal fun CardRange.range(length: Int): IntRange = start.coerceIn(0, length) until end.coerceIn(0, length)

internal fun List<CardRange>.ranges(): List<IntRange> = map { it.start until it.end }.filterNot(IntRange::isEmpty)

private fun List<IntRange>.shiftedInto(range: IntRange): List<IntRange> = mapNotNull { run ->
    val start = maxOf(run.first, range.first)
    val end = minOf(run.last, range.last)

    if (start > end) null else start - range.first..end - range.first
}

private fun IntRange.trimmedIn(text: String): IntRange {
    var start = first
    var end = last + 1

    while (start < end && text[start].isWhitespace()) start++

    while (end > start && text[end - 1].isWhitespace()) end--

    return start until end
}

private fun startsSentence(text: String, start: Int): Boolean {
    val before = text.substring(0, start).trimEnd { it == ' ' || it == ' ' }

    return before.isEmpty() || before.last() == '\n' || before.last() in SENTENCE_ENDS
}

private fun endsSentence(text: String, end: Int): Boolean =
    end >= text.length || text[end - 1] in SENTENCE_ENDS || text.substring(end).startsWith("\n")
