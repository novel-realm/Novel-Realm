package com.novelrealm.mobile.feature.reader.page

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

private const val BLOCK = 4

class ReaderScreenStateTest {

    @Test
    fun aPanelCoversThePageUntilItCloses() {
        val chrome = ReaderChromeState()

        chrome.cover()
        assertTrue(chrome.pageCovered)

        chrome.uncover()
        assertFalse(chrome.pageCovered)
    }

    @Test
    fun twoPanelsCoverThePageUntilBothClose() {
        val chrome = ReaderChromeState()

        chrome.cover()
        chrome.cover()
        chrome.uncover()

        assertTrue(chrome.pageCovered)
    }

    @Test
    fun theSettingsCoverThePageWhileTheyAreOpen() {
        val chrome = ReaderChromeState()

        chrome.toggleSettings()
        assertTrue(chrome.pageCovered)

        chrome.closeSettings()
        assertFalse(chrome.pageCovered)
    }

    @Test
    fun theDrawerOfTheQuotesCoversThePageWithoutTheBarsItWasAskedFrom() {
        val chrome = ReaderChromeState(barsVisible = true)

        chrome.openQuotes()
        assertTrue(chrome.pageCovered)
        assertFalse(chrome.barsVisible)

        chrome.closeQuotes()
        assertFalse(chrome.pageCovered)
    }

    @Test
    fun theReadingPercentIsUnknownUntilThePageIsLaidOut() {
        val screen = screenState(listOf("Premier.", "Second."))

        assertEquals(UNMEASURED_PERCENT, screen.percent)
        assertNull(screen.page.topAnchor())
    }

    @Test
    fun thePageKeepsTheQuoteOfItsChapterInItsGeometry() {
        val screen = screenState(listOf("Premier.", "Second."))

        assertSame(screen.page, screen.quote.layout.geometry)
        assertEquals(emptyList<Int>(), screen.page.shownBlocks)
    }

    @Test
    fun quotingFromAThreadSelectsItsTextUntilTheReaderDismissesIt() {
        val screen = screenState(blocks = listOf("Premier.", "Second."))

        screen.quotedBlock(1)?.let(screen.quote::selectParagraph)
        assertEquals("Second.", screen.quote.range?.textIn(screen.blocks))

        screen.quote.clear()
        assertFalse(screen.quote.active)
    }

    @Test
    fun aQuoteOfABlockOutsideTheChapterIsIgnored() {
        val screen = screenState(blocks = listOf("Premier."))

        screen.quotedBlock(BLOCK)?.let(screen.quote::selectParagraph)
        assertFalse(screen.quote.active)
    }

    @Test
    fun scrollingInlineCommentsAfterAJumpNeverFinishesTheChapter() {
        assertNull(progressFromScroll(previous = 100, current = 100, inDiscussion = false))
        assertNull(progressFromScroll(previous = 100, current = 90, inDiscussion = false))
        assertNull(progressFromScroll(previous = 60, current = 100, inDiscussion = true))
        assertNull(progressFromScroll(previous = UNMEASURED_PERCENT, current = 40, inDiscussion = false))
    }

    @Test
    fun readingTheLastLinesBeforeTheThreadStillFinishesTheChapter() {
        assertEquals(75, progressFromScroll(previous = 50, current = 75, inDiscussion = false))
        assertEquals(100, progressFromScroll(previous = 88, current = 100, inDiscussion = false))
    }

    @Test
    fun theScreenMadeAgainWhenTheCommunityArrivesLeavesThePageWhereItWas() {
        val screen = screenState(listOf("Premier.", "Second."))

        screen.placed = true

        val linked = ReaderScreenState(screen.keys.copy(chapterId = 512), screen.quote, screen.chrome, screen.page,
            screen.swipe, PassageFocus())

        assertTrue(linked.placed)
    }
}
