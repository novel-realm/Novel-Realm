package com.novelrealm.mobile.feature.reader.quote.selection

import androidx.compose.runtime.mutableStateOf
import com.novelrealm.mobile.feature.reader.quote.creation.ChapterQuoteAction
import com.novelrealm.mobile.feature.reader.quote.creation.ChapterQuoteUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuoteSelectionStateTest {
    private val blocks = listOf("Il pleut.", "Au matin.")
    private val state = mutableStateOf(ChapterQuoteUiState())
    private val actions = mutableListOf<ChapterQuoteAction>()
    private val selection = QuoteSelectionState(blocks, state, onAction = actions::add)

    @Test
    fun quotingFromTheThreadSelectsItsWholeParagraphOnThePage() {
        selection.selectParagraph(1)
        assertEquals(listOf(ChapterQuoteAction.Select(QuoteRange.inBlock(1, 0, blocks[1].length))), actions)
    }

    @Test
    fun anUnknownParagraphCannotStartASelection() {
        selection.selectParagraph(blocks.size)
        assertTrue(actions.isEmpty())
    }

    @Test
    fun theToolbarTracksTheCurrentRangeAndIgnoresCoordinatesFromAnOlderChapterText() {
        state.value = ChapterQuoteUiState(selection = QuoteRange.inBlock(0, 0, 2))
        assertTrue(selection.active)

        state.value = ChapterQuoteUiState(selection = QuoteRange.inBlock(2, 0, 2))
        assertFalse(selection.active)
    }

    @Test
    fun threadSelectionIgnoresEmptyAndWhitespaceOnlyParagraphs() {
        val blank = QuoteSelectionState(listOf("", "  "), state, onAction = actions::add)
        blank.selectParagraph(0)
        blank.selectParagraph(1)

        assertTrue(actions.isEmpty())
    }

    @Test
    fun selectingTheWholeParagraphKeepsPunctuationAndTrailingSpace() {
        val text = "« Une phrase… » La suite.  "
        val page = QuoteSelectionState(listOf(text), state, onAction = actions::add)
        page.selectParagraph(0)

        assertEquals(listOf(ChapterQuoteAction.Select(QuoteRange.inBlock(0, 0, text.length))), actions)
    }
}
