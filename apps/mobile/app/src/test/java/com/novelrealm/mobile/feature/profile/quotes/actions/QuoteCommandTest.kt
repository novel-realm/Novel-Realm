package com.novelrealm.mobile.feature.profile.quotes.actions

import org.junit.Assert.assertEquals
import org.junit.Test

class QuoteCommandTest {
    @Test
    fun anUnpublishedQuoteOffersToPublishItAndNoPin() {
        val commands = quoteCommands(QuoteFacts(published = false, pinned = false, quote = true))

        assertEquals(listOf(QuoteCommand.Publish, QuoteCommand.MarkSpoiler, QuoteCommand.Share,
            QuoteCommand.Select, QuoteCommand.Delete), commands)
    }

    @Test
    fun aPublishedQuoteOffersToPinItAndToTakeItOffTheFil() {
        val commands = quoteCommands(QuoteFacts(published = true, pinned = false, quote = true))

        assertEquals(listOf(QuoteCommand.Pin, QuoteCommand.Withdraw, QuoteCommand.MarkSpoiler,
            QuoteCommand.Share, QuoteCommand.Select, QuoteCommand.Delete), commands)
    }

    @Test
    fun thePinnedQuoteOffersToUnpinIt() {
        val commands = quoteCommands(QuoteFacts(published = true, pinned = true, quote = true))

        assertEquals(listOf(QuoteCommand.Unpin, QuoteCommand.Withdraw, QuoteCommand.MarkSpoiler,
            QuoteCommand.Share, QuoteCommand.Select, QuoteCommand.Delete), commands)
    }

    @Test
    fun aQuoteMarkedAsASpoilerOffersToTakeTheMarkBack() {
        val commands = quoteCommands(QuoteFacts(published = true, pinned = false, quote = true, spoiler = true))

        assertEquals(listOf(QuoteCommand.Pin, QuoteCommand.Withdraw, QuoteCommand.UnmarkSpoiler,
            QuoteCommand.Share, QuoteCommand.Select, QuoteCommand.Delete), commands)
    }

    @Test
    fun aPublicationWithoutItsQuoteCanNeitherBePublishedNorDeleted() {
        val commands = quoteCommands(QuoteFacts(published = true, pinned = false, quote = false))

        assertEquals(listOf(QuoteCommand.Pin, QuoteCommand.Withdraw, QuoteCommand.Share, QuoteCommand.Select),
            commands)
    }

    @Test
    fun onlyDeletingIsDestructive() {
        assertEquals(listOf(QuoteCommand.Delete), QuoteCommand.entries.filter { it.destructive })
    }
}
