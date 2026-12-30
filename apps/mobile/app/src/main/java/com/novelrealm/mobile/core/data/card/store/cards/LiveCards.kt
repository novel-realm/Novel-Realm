package com.novelrealm.mobile.core.data.card.store.cards

import com.novelrealm.client.model.QuoteResponse
import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.data.passage.CardSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf

/** The cards this phone holds of the [quotes], by quote: a list shows them before the server has them. */
fun CardStore.cards(quotes: Collection<Long>): Flow<Map<Long, CardPrint>> {
    if (quotes.isEmpty()) return flowOf(emptyMap())

    return combine(quotes.map(::card)) { prints ->
        quotes.zip(prints).mapNotNull { (quote, print) -> print?.let { quote to it } }.toMap()
    }
}

/** The card of a [quote] of the member's own as this phone holds it, which the server may not have yet. */
suspend fun CardStore.card(quote: QuoteResponse): CardSource = latest(CardSource.of(quote))

internal suspend fun CardStore.latest(source: CardSource): CardSource =
    source.live(source.quoteId?.let { card(it).first() })
