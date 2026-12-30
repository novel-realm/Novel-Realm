package com.novelrealm.mobile.core.carddraw.type.setting

import com.novelrealm.mobile.core.carddraw.composition.layout.CardJob
import com.novelrealm.mobile.core.carddraw.press.CardMode
import com.novelrealm.mobile.core.carddraw.type.lines.Token
import com.novelrealm.mobile.core.data.card.dressing.cardWords
import com.novelrealm.mobile.core.data.card.dressing.keptIn
import com.novelrealm.mobile.core.data.card.dressing.shown
import com.novelrealm.mobile.core.data.card.dressing.worn
import com.novelrealm.mobile.core.data.card.recipe.CardMark
import com.novelrealm.mobile.core.data.card.recipe.CardRange

private const val LONG_PASSAGE = 180
private const val TILE_LENGTH = 30
private const val SHORT_ENDING = 3
private const val SENTENCE_END = ".!?…"
private const val ELLIPSIS = "[…]"
private const val NARROW = '\u202f'
private val opening = Regex("« ")
private val closing = Regex(" (?=[?!;:»])")

internal class Passage(private val job: CardJob) {
    private val options = job.recipe.words
    private val whole = job.mode == CardMode.PHRASE
    private val kept = options.keptIn(job.subject.words)
    val marks: List<CardMark> = when {
        job.tile || job.blank -> emptyList()
        whole && kept != null -> options.marks
        else -> options.worn(job.subject.words, job.look)
    }

    val tokens: List<Token> = when {
        job.blank -> emptyList()
        job.tile -> tokens(shorten(if (kept == null) job.body else options.shown(job.subject.words)))
        kept == null || whole -> tokens(job.body)
        else -> excerpt(tokens(job.body), kept)
    }

    val length = tokens.sumOf { it.text.length + if (it.spaced) 1 else 0 }
    val long = length > LONG_PASSAGE
    val dense = long && tokens.count { !it.spaced } > tokens.size / 2

    fun context(text: String): List<Token> = tokens(text, context = true)

    private fun tokens(text: String, context: Boolean = false): List<Token> {
        val tidy = text.replace(opening, "«$NARROW").replace(closing, NARROW.toString())
        var last = 0

        return cardWords(text).map { range ->
            val word = tidy.substring(range.start, range.end)
            val gap = text.substring(last, range.start)
            last = range.end

            Token(
                if (job.look.capitals) word.uppercase(job.locale) else word,
                range, gap.contains('\n'), gap.isNotEmpty(), context,
            )
        }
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

    fun faint(range: CardRange): Boolean =
        whole && kept != null && (range.start >= kept.end || range.end <= kept.start)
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
