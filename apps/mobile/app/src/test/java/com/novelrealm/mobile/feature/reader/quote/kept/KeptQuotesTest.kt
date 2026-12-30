package com.novelrealm.mobile.feature.reader.quote.kept

import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.data.passage.CardSource
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeptQuotesTest {
    private val card = CardSource(CardPassage("One", 1, "Book", null, 1, ""), quoteId = 1, postId = 7)
    private val first = KeptQuote(1, "One", QuoteRange.inBlock(0, 0, 3), card)
    private val second = KeptQuote(2, "Two", QuoteRange.inBlock(0, 4, 7))
    private val none = KeptQuotes()

    @Test
    fun undoCannotBringBackAQuoteRemovedOnAnotherPhoneWhileTheNoticeWasOpen() {
        val removed = none.withPlaced(listOf(first)).without(first.id).withPlaced(emptyList())

        assertTrue(removed.withRestored(first).withPlaced(emptyList()).quotes.isEmpty())
    }

    @Test
    fun undoUsesTheLatestPlacementAndPublication() {
        val moved = first.copy(range = QuoteRange.inBlock(2, 0, 3), source = card.copy(postId = null))
        val removed = none.withPlaced(listOf(first)).without(first.id).withPlaced(listOf(moved))

        assertEquals(listOf(moved), removed.withRestored(first).quotes)
    }

    @Test
    fun restoringTheRemovedQuotePreservesItsPublicationAndReadingOrder() {
        val removed = none.withPlaced(listOf(second, first)).withCard(first, fresh = false).without(first.id)

        assertEquals(listOf(second), removed.quotes)
        assertNull(removed.card)

        val restored = removed.withRestored(first)

        assertEquals(listOf(first, second), restored.quotes)
        assertNull(restored.card)
    }

    @Test
    fun dismissingTheCardKeepsTheQuoteAndReopeningItOffersDeletion() {
        val made = none.withQuote(first).withCard(first, fresh = true)
        assertEquals(OpenQuoteCard(first, fresh = true), made.card)

        val dismissed = made.withoutCard()
        assertNull(dismissed.card)
        assertEquals(listOf(first), dismissed.quotes)

        assertEquals(OpenQuoteCard(first), dismissed.withCard(first, fresh = false).card)
    }

    @Test
    fun aLoadKeepsTheCreationStillWaitingForTheServer() {
        val pending = second.copy(id = -1)

        assertEquals(listOf(first, pending), none.withQuote(pending).withPlaced(listOf(first)).quotes)
    }

    @Test
    fun aLateSnapshotCannotCloseANewCardButARemovalOnAnotherPhoneDoes() {
        val draft = first.copy(id = -1)
        val saved = none.withQuote(draft).withCard(draft, fresh = true).withConfirmed(draft, first, created = true)
        val late = saved.withPlaced(emptyList())

        assertEquals(first, late.card?.quote)
        assertEquals(listOf(first), late.quotes)

        val removed = late.withPlaced(listOf(first)).withPlaced(emptyList())

        assertNull(removed.card)
        assertTrue(removed.quotes.isEmpty())
    }

    @Test
    fun onlyTheFirstActionWaitsForTheServerAndDismissalForgetsIt() {
        val draft = first.copy(id = -1)
        val asked = none.withQuote(draft).withCard(draft, fresh = true)
            .onCard { boundFor(QuoteDestination.Customize).boundFor(QuoteDestination.Share) }
        val saved = asked.withConfirmed(draft, first, created = true)

        assertEquals(OpenQuoteCard(first, fresh = true, QuoteDestination.Customize), saved.card)
        assertEquals(OpenQuoteCard(second), saved.withoutCard().withCard(second, fresh = false).card)
    }

    @Test
    fun theCardWaitsUnderTheEditorAndMakesRoomForTheSharing() {
        val open = none.withQuote(first).withCard(first, fresh = true)

        val back = open.onCard { boundFor(QuoteDestination.Customize).departed()?.pageLeft() }

        assertEquals(OpenQuoteCard(first), back.card)
        assertNull(open.onCard { boundFor(QuoteDestination.Share).departed() }.card)
        assertNull(open.onCard { pageLeft() }.card)
        assertNull(back.onCard { pageLeft() }.card)
    }
}
