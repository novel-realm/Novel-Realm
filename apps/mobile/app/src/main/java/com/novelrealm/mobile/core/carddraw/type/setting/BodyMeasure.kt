package com.novelrealm.mobile.core.carddraw.type.setting

import android.graphics.Rect
import com.novelrealm.mobile.core.carddraw.composition.layout.CardRoom
import com.novelrealm.mobile.core.carddraw.picture.font.glyphs
import com.novelrealm.mobile.core.carddraw.type.lines.INITIAL_ROWS
import com.novelrealm.mobile.core.carddraw.type.lines.Initial
import com.novelrealm.mobile.core.carddraw.type.lines.LetterMarks
import com.novelrealm.mobile.core.carddraw.type.lines.MeasuredWord
import com.novelrealm.mobile.core.carddraw.type.lines.Token
import com.novelrealm.mobile.core.carddraw.type.lines.TypeMetrics
import com.novelrealm.mobile.core.data.card.recipe.CardAlign
import com.novelrealm.mobile.core.data.card.recipe.CardDecor
import java.text.BreakIterator
import kotlin.math.roundToInt

private const val INITIAL_THRESHOLD = 40
private const val TILE_SCALE = 1.45f
private const val INITIAL_CLEARANCE = .1f
private const val STACK_CLEARANCE = .04f
private const val OPENING = "«“\"'‘-–—"

internal class BodyMeasure(room: CardRoom, val passage: Passage) {
    private val job = room.job
    val face = BodyFace(room, passage)
    private val paint = face.paint().apply { letterSpacing = 0f }
    private val space = advance(" ")
    private val cap = ascent("H")
    private val leading = lineSpace()
    private val drop = dropCap()
    val metrics = TypeMetrics(
        cap, ascent("x"), leading, face.maximum * (if (job.tile) TILE_SCALE else 1f), drop, passage.dense,
    )

    val words = measure(passage.tokens.mapIndexed { index, word ->
        if (index == 0 && drop != null) word.copy(text = word.text.drop(drop.text.length)) else word
    })

    fun context(text: String, before: Boolean): List<MeasuredWord> =
        if (text.isBlank()) pageImpressions(before, space) else measure(passage.context(text))

    private fun measure(tokens: List<Token>): List<MeasuredWord> = tokens.map {
        val word = it.copy(text = face.voice.glyphs(it.text))

        MeasuredWord(word, advance(word.text), space)
    }

    /** The leading of the voice, or what keeps apart two lines of letters that stack accents, as in Vietnamese. */
    private fun lineSpace(): Float {
        val stacked = passage.tokens.filter { LetterMarks(it.text).above > 1 }

        if (stacked.isEmpty()) return face.leading

        val highest = stacked.minOf { extent(it.text).start }
        val lowest = passage.tokens.maxOf { extent(it.text).endInclusive }

        return maxOf(face.leading, lowest - highest + STACK_CLEARANCE)
    }

    /** How high the ink of [text] rises from its baseline, for letters of size one. */
    fun ascent(text: String): Float = -extent(text).start

    /** The highest and the lowest ink of [text] from its baseline, for letters of size one. */
    fun extent(text: String): ClosedFloatingPointRange<Float> {
        val bounds = Rect()
        paint.getTextBounds(text, 0, text.length, bounds)

        return bounds.top / MEASURE_AT..bounds.bottom / MEASURE_AT
    }

    // Tracking includes the trailing edge in the advance. Android omits that edge when shaping a word alone.
    private fun advance(text: String): Float {
        val tracking = text.codePointCount(0, text.length) * face.tracking

        val advances = FloatArray(text.length)
        paint.getTextWidths(text, advances)

        return (advances.sumOf { it.roundToInt() } / MEASURE_AT + tracking).coerceAtLeast(0f)
    }

    private fun initial(word: String): String? {
        val start = word.indexOfFirst { it !in OPENING && !it.isWhitespace() }

        if (start < 0 || !word[start].isLetter()) return null

        val breaks = BreakIterator.getCharacterInstance(job.locale).apply { setText(word) }
        val source = word.take(breaks.following(start))

        return source.uppercase(job.locale).takeIf { it.length == source.length }
    }

    private fun dropCap(): Initial? {
        val enabled = job.look.decor == CardDecor.DROP_CAP && !job.tile && job.look.align == CardAlign.LEFT
        val word = passage.tokens.firstOrNull()?.text.orEmpty()
        val letter = if (enabled && passage.length > INITIAL_THRESHOLD) initial(word) else null

        if (letter == null) return null

        val scale = ((INITIAL_ROWS - 1) * leading + cap) / cap
        val glyphs = face.voice.glyphs(letter)

        return Initial(glyphs, scale, paint.measureText(glyphs) / MEASURE_AT * scale + INITIAL_CLEARANCE)
    }
}
