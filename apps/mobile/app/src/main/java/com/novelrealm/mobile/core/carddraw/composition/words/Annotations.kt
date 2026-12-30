package com.novelrealm.mobile.core.carddraw.composition.words

import android.graphics.Canvas
import com.novelrealm.mobile.core.carddraw.composition.light.LetterInk
import com.novelrealm.mobile.core.carddraw.press.TypedLine
import com.novelrealm.mobile.core.carddraw.press.TypedRun
import com.novelrealm.mobile.core.carddraw.press.TypedText
import com.novelrealm.mobile.core.carddraw.stroke.brush
import com.novelrealm.mobile.core.carddraw.stroke.circle
import com.novelrealm.mobile.core.carddraw.stroke.felt
import com.novelrealm.mobile.core.carddraw.stroke.lightFelt
import com.novelrealm.mobile.core.carddraw.stroke.pen
import com.novelrealm.mobile.core.carddraw.stroke.penUnderMarker
import com.novelrealm.mobile.core.carddraw.type.setting.BodyMeasure
import com.novelrealm.mobile.core.carddraw.type.setting.SetLine
import com.novelrealm.mobile.core.carddraw.type.setting.SetWord
import com.novelrealm.mobile.core.data.card.recipe.CardMark
import com.novelrealm.mobile.core.data.card.recipe.CardPen
import com.novelrealm.mobile.core.data.card.recipe.CardRange

private const val SEED = 3
private const val PEN_DEPTH = .6f

internal class Annotations(
    private val ink: LetterInk,
    private val body: BodyMeasure,
) {
    private val xHeight = body.metrics.xHeight
    private val marks = body.passage.marks

    val last: TypedText? get() = ink.layer.text.lines.lastOrNull()?.let { line ->
        marks.lastOrNull { mark -> line.words.any { mark.covers(it.token.range) } }?.let { mark ->
            line.annotated(mark)
        }
    }

    fun draw(canvas: Canvas) {
        ink.layer.text.lines.forEachIndexed { index, line ->
            marks.forEach { mark ->
                val text = line.annotated(mark)

                if (text.lines.single().runs.isNotEmpty()) draw(canvas, mark.pen, text, index + SEED)
            }
        }
    }

    private fun draw(canvas: Canvas, kind: CardPen, text: TypedText, seed: Int) {
        val color = ink.colors.line

        when (kind) {
            CardPen.MARKER -> highlight(canvas, text, seed)
            CardPen.PEN -> pen(canvas, text, ink.pen(false), seed)
            CardPen.MARKER_AND_PEN -> {
                highlight(canvas, text, seed)
                penUnderMarker(canvas, text, ink.pen(true), seed)
            }
            CardPen.BRUSH -> brush(canvas, text, color, seed)
            CardPen.CIRCLE -> circle(canvas, text, color, seed)
            CardPen.COLOR -> Unit
        }
    }

    private fun highlight(canvas: Canvas, text: TypedText, seed: Int) {
        if (ink.bright) lightFelt(canvas, text, ink.colors.mark, ink.strength) else felt(canvas, text, ink.dye, seed)
    }

    private fun SetLine.annotated(mark: CardMark): TypedText {
        val text = typed(xHeight, runs(mark))

        if (!ink.turned) return text

        val covered = words.filter { mark.covers(it.token.range) }.joinToString("") { it.token.text }
        val letters = body.extent(covered)
        val depth = if (mark.pen == CardPen.MARKER_AND_PEN) PEN_DEPTH * xHeight else 0f
        val low = maxOf(letters.endInclusive, depth)

        return text.copy(letters = letters.start * size..low * size)
    }

    fun color(word: SetWord): Int {
        val mark = marks.firstOrNull { !it.pen.line && it.covers(word.token.range) }

        return ink.word(mark?.pen)
    }
}

private fun CardMark.covers(range: CardRange) = range.end > start && range.start < end && range.start != range.end

private fun SetLine.runs(mark: CardMark): List<TypedRun> = buildList {
    var start: Float? = null

    words.forEachIndexed { index, word ->
        if (mark.covers(word.token.range)) {
            if (start == null) start = word.x
        } else if (start != null) {
            add(TypedRun(requireNotNull(start), words[index - 1].right))
            start = null
        }
    }

    start?.let { add(TypedRun(it, right)) }
}

internal fun SetLine.typed(xHeight: Float, runs: List<TypedRun> = listOf(TypedRun(left, right))): TypedText =
    TypedText(xHeight * size, leading, listOf(TypedLine(y, right, runs)))
