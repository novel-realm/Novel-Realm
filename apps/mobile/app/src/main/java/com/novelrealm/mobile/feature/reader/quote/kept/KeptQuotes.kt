package com.novelrealm.mobile.feature.reader.quote.kept

import com.novelrealm.client.model.QuoteResponse
import com.novelrealm.mobile.core.data.passage.CardSource
import com.novelrealm.mobile.core.ui.date.parseInstant
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteRange
import java.time.Instant

/** A quote placed on the phone's blocks. A negative id lasts only until the server answers a creation. */
data class KeptQuote(
    val id: Long,
    val text: String,
    val range: QuoteRange,
    val source: CardSource? = null,
    val createdAt: Instant? = null,
) {
    companion object {
        fun of(quote: QuoteResponse, range: QuoteRange) =
            KeptQuote(quote.id, quote.quotedText, range, CardSource.of(quote), parseInstant(quote.createdAt))
    }
}

enum class QuoteDestination { Customize, Share }

/**
 * The card open on [quote]. [fresh] offers to take back the quote just made instead of deleting it. The [destination]
 * asked for waits until the server knows the quote. [awaited] is a card La Forge flies back to when it closes.
 */
data class OpenQuoteCard(
    val quote: KeptQuote,
    val fresh: Boolean = false,
    val destination: QuoteDestination? = null,
    val awaited: Boolean = false,
) {
    /** The first destination asked for holds until the card leaves for it. */
    fun boundFor(destination: QuoteDestination): OpenQuoteCard = copy(destination = this.destination ?: destination)

    /**
     * The card left for its destination. It stays open under La Forge, on a quote that is no longer the one just made;
     * the sharing sheet takes its place.
     */
    fun departed(): OpenQuoteCard? =
        if (destination == QuoteDestination.Customize) OpenQuoteCard(quote, awaited = true) else null

    /** The reader left the page: the card closes, unless they are coming back to it. */
    fun pageLeft(): OpenQuoteCard? = if (awaited) copy(awaited = false) else null
}

/**
 * The open chapter's quotes in reading order, with the [card] open on one of them. [observed] is the last list placed
 * from disk or the server, which may still hold the quotes the member removed since, [hidden].
 */
data class KeptQuotes(
    val quotes: List<KeptQuote> = emptyList(),
    val card: OpenQuoteCard? = null,
    private val observed: Map<Long, KeptQuote> = emptyMap(),
    val hidden: Set<Long> = emptySet(),
) {
    fun byId(id: Long): KeptQuote? = quotes.find { it.id == id }

    /** The quotes [placed] from disk or the server, with what the member did that they do not hold yet. */
    fun withPlaced(placed: List<KeptQuote>): KeptQuotes {
        val incoming = placed.associateBy { it.id }
        val removed = hidden.filterTo(mutableSetOf()) { it !in observed || it in incoming }

        // A save can finish while the collector is placing an older snapshot on the chapter.
        val pending = quotes.filter { it.id < 0 || it.id !in observed && it.id !in incoming }
        val visible = placed.filterNot { saved -> saved.id in removed || pending.any { it.range == saved.range } }
        val current = KeptQuotes((visible + pending).sortedBy { it.range.start }, observed = incoming, hidden = removed)

        return current.copy(card = card?.let { open -> current.byId(open.quote.id)?.let { open.copy(quote = it) } })
    }

    fun withQuote(quote: KeptQuote): KeptQuotes = copy(
        quotes = (quotes.filterNot { it.id == quote.id } + quote).sortedBy { it.range.start },
        hidden = hidden - quote.id,
    )

    fun without(id: Long): KeptQuotes = copy(
        quotes = quotes.filterNot { it.id == id },
        card = card?.takeUnless { it.quote.id == id },
        hidden = if (id > 0) hidden + id else hidden,
    )

    fun restorable(quote: KeptQuote): KeptQuote? = when {
        quote.id < 0 -> quote
        quote.id in hidden -> observed[quote.id] ?: quote
        else -> null
    }

    fun withRestored(quote: KeptQuote): KeptQuotes = restorable(quote)?.let(::withQuote) ?: this

    /** [saved] is what the server answered for [draft]: a quote not [created] was there before, so it is not fresh. */
    fun withConfirmed(draft: KeptQuote, saved: KeptQuote, created: Boolean): KeptQuotes = copy(
        quotes = quotes - draft,
        card = if (card?.quote == draft) card.copy(quote = saved, fresh = card.fresh && created) else card,
    ).withQuote(saved)

    fun withCard(quote: KeptQuote, fresh: Boolean): KeptQuotes = copy(card = OpenQuoteCard(quote, fresh))

    fun withoutCard(): KeptQuotes = copy(card = null)

    fun onCard(change: OpenQuoteCard.() -> OpenQuoteCard?): KeptQuotes = copy(card = card?.change())
}
