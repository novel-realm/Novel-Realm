package com.novelrealm.mobile.feature.reader.overlay

import com.novelrealm.mobile.feature.reader.page.chapterQuotes
import com.novelrealm.mobile.feature.reader.page.place
import com.novelrealm.mobile.feature.reader.page.screenState
import com.novelrealm.mobile.feature.reader.quote.kept.KeptQuote
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderPageAreaTest {
    private val quotes = chapterQuotes()
    private val screen = screenState(listOf("A sentence."), quotes)
    private val kept = KeptQuote(1, "sentence", QuoteRange.inBlock(0, 2, 10))

    @Test
    fun theFirstTapDismissesTheCardAndOnlyTheNextOneShowsTheBars() {
        screen.quote.openCard(kept)

        val taps = List(3) {
            screen.tapPage()
            (screen.quoteCard != null) to screen.barsShown
        }

        assertEquals(listOf(false to false, false to true, false to false), taps)
    }

    @Test
    fun closingACardOpenedFromTheMenuDoesNotRevealTheBarsUnderIt() {
        screen.chrome.showBars()
        screen.quote.openCard(kept)
        assertFalse(screen.barsShown)

        screen.tapPage()

        assertNull(screen.quoteCard)
        assertFalse(screen.barsShown)
    }

    @Test
    fun scrollingEitherWayDismissesTheControlsWithoutBringingThemBack() {
        screen.tapPage()
        screen.dismissControls()
        screen.dismissControls()
        assertFalse(screen.barsShown)

        quotes.place(kept)
        screen.quote.openCard(kept)
        screen.dismissControls()

        assertNull(screen.quoteCard)
        assertEquals(listOf(kept), screen.keptQuotes.quotes)
    }

    @Test
    fun aSelectionReplacesTheCardAndATapEndsItWithoutShowingTheBars() {
        screen.quote.openCard(kept)
        screen.quote.selectParagraph(0)

        assertNull(screen.quoteCard)
        assertTrue(screen.quote.active)

        screen.tapPage()

        assertFalse(screen.quote.active)
        assertFalse(screen.barsShown)
    }

    @Test
    fun aCoveredPageIgnoresTapsAndTheEndOfAFling() {
        screen.tapPage()
        screen.chrome.toggleSettings()
        screen.tapPage()
        screen.dismissControls()
        screen.chrome.closeSettings()

        assertTrue(screen.barsShown)
    }
}
