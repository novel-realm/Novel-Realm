package com.novelrealm.mobile.core.designsystem.field

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DraftFieldStateTest {

    @Test
    fun aRejectedInsertionPreservesTheCaretAndComposition() {
        val before = TextFieldValue("Alice", TextRange(1), TextRange(0, 2))
        val inserted = TextFieldValue("AXlice", TextRange(2))
        val replaced = TextFieldValue("Anice", TextRange(2))

        assertEquals(before, inserted.within(5, before))
        assertEquals(replaced, replaced.within(5, before))
    }

    @Test
    fun aDraftSetFromOutsidePutsTheCursorAtItsEnd() {
        val field = DraftFieldState("")

        field.sync("@Carole ")

        assertEquals(TextFieldValue("@Carole ", TextRange(8)), field.value)
    }

    @Test
    fun aPickedMentionMovesTheCursorPastThePseudo() {
        val field = DraftFieldState("")
        field.edit(TextFieldValue("Salut @Ca", TextRange(9)))

        field.sync("Salut @Carole ")

        assertEquals(TextRange(14), field.value.selection)
    }

    @Test
    fun aStateThatLagsBehindTheTypingLeavesTheFieldAsItIs() {
        val field = DraftFieldState("")
        assertEquals("B", field.edit(TextFieldValue("B", TextRange(1))))
        assertEquals("Br", field.edit(TextFieldValue("Br", TextRange(2))))

        field.sync("B")
        field.sync("Br")

        assertEquals(TextFieldValue("Br", TextRange(2)), field.value)
    }

    @Test
    fun aFieldRedrawnBeforeTheStateAnswersKeepsTheLetterJustTyped() {
        val field = DraftFieldState("")
        field.edit(TextFieldValue("B", TextRange(1)))
        field.sync("B")
        field.edit(TextFieldValue("Br", TextRange(2)))

        field.sync("B")
        assertEquals(TextFieldValue("Br", TextRange(2)), field.value)

        field.sync("Br")
        field.sync("")
        assertEquals(TextFieldValue(""), field.value)
    }

    @Test
    fun aCursorMoveSendsNothing() {
        val field = DraftFieldState("Bravo")

        assertNull(field.edit(TextFieldValue("Bravo", TextRange(2))))
        assertEquals(TextRange(2), field.value.selection)
    }

    @Test
    fun aTextTheStateCutsShowsCutInTheField() {
        val field = DraftFieldState("")
        field.edit(TextFieldValue("Bonjour", TextRange(7)))

        field.sync("Bonj")

        assertEquals(TextFieldValue("Bonj", TextRange(4)), field.value)
    }

    @Test
    fun aQueryTheStateEmptiesEmptiesTheField() {
        val field = DraftFieldState("roman")

        field.sync("")

        assertEquals(TextFieldValue(""), field.value)
    }
}
