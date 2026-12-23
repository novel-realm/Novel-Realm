package com.novelrealm.mobile.feature.novel.notes

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.novelrealm.mobile.core.data.novelchange.MAX_NOTES_LENGTH
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val EMOJI = "\uD83C\uDF0A"

/** The length of the notes, which the server refuses past its limit with the whole novel. */
class NotesLimitTest {

    private fun field(text: String, caret: Int = text.length) = TextFieldValue(text, TextRange(caret))

    /** [before] with [pasted] at [caret], as the field gives it. */
    private fun paste(before: String, pasted: String, caret: Int = before.length): TextFieldValue =
        field(before).edit(field(before.replaceRange(caret, caret, pasted), caret + pasted.length))

    @Test
    fun aPastePastTheLimitIsCutAndTheTextAroundItKept() {
        val before = "a".repeat(MAX_NOTES_LENGTH - 5) + "end"

        val after = paste(before, "12345", caret = MAX_NOTES_LENGTH - 5)

        assertEquals("a".repeat(MAX_NOTES_LENGTH - 5) + "12end", after.text)
        assertEquals(TextRange(MAX_NOTES_LENGTH - 3), after.selection)
    }

    @Test
    fun aCutNeverSplitsAnEmoji() {
        val after = paste("a".repeat(MAX_NOTES_LENGTH - 1), EMOJI)

        assertEquals("a".repeat(MAX_NOTES_LENGTH - 1), after.text)
    }

    @Test
    fun notesAlreadyPastTheLimitOnlyShrink() {
        val long = "a".repeat(MAX_NOTES_LENGTH + 100)

        assertEquals(long, paste(long, "b").text)
        assertEquals(long.dropLast(1), field(long).edit(field(long.dropLast(1))).text)
    }

    @Test
    fun theLengthShowsOnlyNearTheLimit() {
        assertFalse(nearNotesLimit(MAX_NOTES_LENGTH / 2))
        assertTrue(nearNotesLimit(MAX_NOTES_LENGTH - 1))
    }
}
