package com.novelrealm.mobile.core.ui.composer

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ComposerBarTest {

    @Test
    fun aQuickEmojiReplacesTheSelection() {
        val field = TextFieldValue("Superbe !", TextRange(8, 9))
        assertEquals(TextFieldValue("Superbe 🔥", TextRange(10)), field.insertAtSelection("🔥"))
    }

    @Test
    fun aPrivateMessageCountsEachSupplementaryCharacterOnce() {
        val content = ComposerBarContent("Read 📚", "", null, maxLength = 6, canSend = true, privateMessage = true)

        assertEquals(6, content.length)
        assertTrue(content.sendable)
        assertFalse(content.copy(draft = "Read 📚!").sendable)
    }

    @Test
    fun aDraftPastItsLimitIsKeptButNotSent() {
        val content = ComposerBarContent(draft = "12345", placeholder = "", author = null, maxLength = 5,
            canSend = true)

        assertTrue(content.sendable)
        assertFalse(content.copy(draft = "123456").sendable)
    }
}
