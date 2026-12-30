package com.novelrealm.mobile.core.data.card.shown

import com.novelrealm.client.model.QuoteAnchorResponse
import com.novelrealm.mobile.core.data.card.store.cards.CardStore
import com.novelrealm.mobile.core.data.messages.MessageRepository
import com.novelrealm.mobile.core.data.passage.CardSource
import com.novelrealm.mobile.core.data.passage.QuoteRepository
import com.novelrealm.mobile.core.data.publication.SocialPublicationRepository
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.isGone
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.runningFold

/** Where each kind of card finds the place of its passage, and whether the quote it comes from is still there. */
class CardAnchors internal constructor(private val quotes: QuoteRepository,
    private val posts: SocialPublicationRepository, private val messages: MessageRepository,
    private val cards: CardStore) {

    suspend fun of(origin: CardOrigin): ApiResult<QuoteAnchorResponse> = when (origin) {
        is CardOrigin.Quote -> quotes.anchor(origin.id)
        is CardOrigin.Post -> posts.anchor(origin.id)
        is CardOrigin.Message -> messages.anchor(origin.conversationId, origin.messageId, reveal = true)
    }

    /** Only a quote follows new prints. Posts and messages keep the one they were sent with. */
    fun follow(origin: CardOrigin.Quote, source: CardSource): Flow<CardSource> =
        cards.card(origin.id).runningFold(source) { previous, print -> previous.live(print) }.distinctUntilChanged()

    /** Whether the member deleted their quote [id], which its posts and its messages outlive. */
    suspend fun isGone(id: Long): Boolean = (quotes.anchor(id) as? ApiResult.Error)?.isGone == true
}
