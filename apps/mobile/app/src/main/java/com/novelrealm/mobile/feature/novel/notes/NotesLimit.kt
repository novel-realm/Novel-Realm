package com.novelrealm.mobile.feature.novel.notes

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.novelrealm.mobile.core.data.novelchange.MAX_NOTES_LENGTH

/** The share of the limit from which the notes show their length. */
private const val NEAR_LIMIT = 0.9f

/** Whether notes of [length] characters show it against their limit. */
internal fun nearNotesLimit(length: Int): Boolean = length >= MAX_NOTES_LENGTH * NEAR_LIMIT

/**
 * The [edited] notes, kept within their limit: what was typed or pasted, which ends at the caret, is cut to the room
 * left, never the text around it. Notes already past the limit, as an earlier version let them grow, only shrink.
 */
internal fun TextFieldValue.edit(edited: TextFieldValue): TextFieldValue = when {
    edited.text.length <= maxOf(MAX_NOTES_LENGTH, text.length) -> edited
    text.length > MAX_NOTES_LENGTH -> this
    else -> edited.cutBeforeCaret(edited.text.length - MAX_NOTES_LENGTH) ?: this
}

/** The text without the [excess] characters before its caret, or null when fewer stand there. */
private fun TextFieldValue.cutBeforeCaret(excess: Int): TextFieldValue? {
    val caret = selection.min
    val start = text.wholeCharacterAt(caret - excess)

    return if (start < 0) null else TextFieldValue(text.removeRange(start, caret), TextRange(start))
}

/** [index], or the one before when it falls between the two halves of a character such as an emoji. */
private fun String.wholeCharacterAt(index: Int): Int =
    if (index > 0 && this[index].isLowSurrogate() && this[index - 1].isHighSurrogate()) index - 1 else index
