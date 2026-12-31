package com.novelrealm.mobile.core.carddraw.type.setting

import com.novelrealm.mobile.core.carddraw.composition.layout.CardJob
import com.novelrealm.mobile.core.carddraw.press.CardMode
import com.novelrealm.mobile.core.carddraw.type.lines.Token
import com.novelrealm.mobile.core.data.card.dressing.cardWords
import com.novelrealm.mobile.core.data.card.dressing.keptIn
import com.novelrealm.mobile.core.data.card.dressing.shown
import com.novelrealm.mobile.core.data.card.dressing.source
import com.novelrealm.mobile.core.data.card.dressing.worn
import com.novelrealm.mobile.core.data.card.recipe.CardMark
import com.novelrealm.mobile.core.data.card.recipe.CardRange
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import java.util.Locale

private const val LONG_PASSAGE = 180
private const val TILE_LENGTH = 30
private const val SHORT_ENDING = 3
private const val SENTENCE_END = ".!?…"
private const val ELLIPSIS = "[…]"
private const val NARROW = '\u202f'
private val opening = Regex("« ")
private val closing = Regex(" (?=[?!;:»])")

internal class Passage(job: CardJob) {
    private val options = job.recipe.words
    private val whole = job.mode == CardMode.PHRASE
    private val kept = options.keptIn(job.subject.words)
    val marks: List<CardMark> = when {
        job.tile || job.blank -> emptyList()
        whole && kept != null -> options.marks
        else -> options.worn(job.subject.words, job.look)
    }

    private val capitals = job.locale.takeIf { job.look.capitals }
    val tokens: List<Token> = when {
        job.blank -> emptyList()
        job.tile -> tokens(shorten(if (kept == null) job.body else options.shown(job.subject.words)), capitals)
        else -> tokens(job.body, capitals, kept.takeUnless { whole })
    }

    val length = tokens.sumOf { it.text.length + if (it.spaced) 1 else 0 }
    val long = length > LONG_PASSAGE
    val dense = long && tokens.count { !it.spaced } > tokens.size / 2

    fun context(text: String): List<Token> = tokens(text, capitals, context = true)

    fun faint(range: CardRange): Boolean =
        whole && kept != null && (range.start >= kept.end || range.end <= kept.start)
}

/** The finished picture in plain text, with the same omissions, punctuation and word spacing. */
internal fun CardRecipe.printedWords(passage: String, language: String?): String {
    val capitals = if (look.capitals) language?.let(Locale::forLanguageTag) ?: Locale.getDefault() else null

    return tokens(words.source(passage), capitals, words.keptIn(passage)).asText()
}

private fun List<Token>.asText(): String = buildString {
    for (token in this@asText) {
        if (isNotEmpty() && token.spaced) append(if (token.paragraph) '\n' else ' ')

        append(token.text)
    }
}

private fun tokens(text: String, capitals: Locale?, kept: CardRange? = null,
    context: Boolean = false): List<Token> {
    val tidy = text.replace(opening, "«$NARROW").replace(closing, NARROW.toString())
    var last = 0

    val words = cardWords(text).map { range ->
        val word = tidy.substring(range.start, range.end)
        val gap = text.substring(last, range.start)
        last = range.end

        Token(
            if (capitals != null) word.uppercase(capitals) else word,
            range, gap.contains('\n'), gap.isNotEmpty(), context,
        )
    }

    return if (kept == null) words else excerpt(words, kept)
}

private fun excerpt(words: List<Token>, range: CardRange): List<Token> {
    val first = words.indexOfFirst { it.range.end > range.start }
    val last = words.indexOfLast { it.range.start < range.end }

    if (first < 0 || last < first) return words

    return buildList {
        if (first > 0 && words[first - 1].text.last() !in SENTENCE_END && !words[first].paragraph) {
            add(Token(ELLIPSIS, CardRange(range.start, range.start)))
        }

        addAll(words.subList(first, last + 1))

        if (last < words.lastIndex && words[last].text.last() !in SENTENCE_END && !words[last + 1].paragraph) {
            add(Token(ELLIPSIS, CardRange(range.end, range.end)))
        }
    }
}

private fun shorten(text: String): String {
    val plain = text.filterNot { it in "«»[]" }.trim()
    val words = cardWords(plain)
    val limit = words.indexOfLast { it.end <= TILE_LENGTH }.coerceAtLeast(0)

    if (words.isEmpty()) return plain

    var end = limit

    while (end > 1 && words[end].end - words[end].start <= SHORT_ENDING && words[end].end < plain.length - 2) end--

    val short = plain.take(words[end].end).trimEnd { it in ",.;:!?\u00a0" }

    return if (words[end].end < text.length - 2) "$short…" else short
}
