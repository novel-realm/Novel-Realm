package com.novelrealm.mobile.core.carddraw.type.setting

import com.novelrealm.mobile.core.carddraw.press.CardBox
import com.novelrealm.mobile.core.carddraw.press.PlacedWord
import com.novelrealm.mobile.core.carddraw.type.lines.MeasuredWord
import com.novelrealm.mobile.core.carddraw.type.lines.Row
import com.novelrealm.mobile.core.carddraw.type.lines.Token
import java.text.Bidi

private const val WORD_ASCENT = .82f
private const val WORD_DESCENT = .26f
internal const val BOX_DESCENT = .22f

internal data class SetWord(val token: Token, val x: Float, val width: Float, val space: Float) {
    val right: Float get() = x + width
}

internal data class SetLine(val y: Float, val size: Float, val leading: Float, val words: List<SetWord>) {
    val left: Float get() = words.first().x
    val right: Float get() = words.last().right

    // Drawing follows visual order. A gesture or screen reader selects a range in the original passage.
    fun targets(): List<PlacedWord> = words.mapNotNull { word ->
        val token = word.token

        // An inserted ellipsis has no characters in the passage to mark.
        if (token.range.start == token.range.end) return@mapNotNull null

        val end = word.right + word.space
        val area = CardBox(word.x, y - size * WORD_ASCENT, end, y + size * WORD_DESCENT)

        PlacedWord(token.text, token.range, area)
    }.sortedBy { it.range.start }
}

internal data class Haze(val line: SetLine, val distance: Int, val opacity: Float)

internal data class Lettering(
    val lines: List<SetLine>,
    val top: Float,
    val size: Float,
    val cut: Float,
    val dx: Float,
    val haze: List<Haze> = emptyList(),
    val page: CardBox? = null,
    val initial: CardBox? = null,
) {
    val end = lines.lastOrNull()?.y ?: top
    val height = end - top
    val left = initial?.left ?: lines.minOfOrNull { it.left } ?: 0f
    val right = lines.maxOfOrNull { it.right } ?: 0f
    val bounds = CardBox(left, top, right, end + (lines.firstOrNull()?.size ?: 0f) * BOX_DESCENT)
}

internal fun Row.position(words: List<MeasuredWord>, origin: Float): List<SetWord> {
    var x = origin

    val ordered = visualOrder(words.subList(start, end))

    return ordered.mapIndexed { i, word ->
        if (i > 0) {
            val gap = if (word === words[start]) ordered.first().gap else word.gap
            x += gap * size
        }

        val next = ordered.getOrNull(i + 1)
        val trailing = if (next != null && next !== words[start]) next.gap else word.space
        val placed = SetWord(word.token, x, word.width * size, trailing * size)
        x = placed.right

        placed
    }
}

private fun visualOrder(words: List<MeasuredWord>): List<MeasuredWord> {
    val line = words.joinToString(" ") { it.token.text.ifEmpty { "\uFFFC" } }

    if (!Bidi.requiresBidi(line.toCharArray(), 0, line.length)) return words

    val bidi = Bidi(line, Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT)
    var start = 0
    val levels = ByteArray(words.size) { index ->
        val level = bidi.getLevelAt(start)
        start += words[index].token.text.length.coerceAtLeast(1) + 1

        level.toByte()
    }

    val ordered = words.toTypedArray()
    Bidi.reorderVisually(levels, 0, ordered, 0, words.size)

    return ordered.asList()
}
