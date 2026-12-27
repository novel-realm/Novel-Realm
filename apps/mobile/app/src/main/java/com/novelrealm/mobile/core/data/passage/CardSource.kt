package com.novelrealm.mobile.core.data.passage

import com.novelrealm.client.model.CreateQuoteRequest
import com.novelrealm.client.model.MessageShareResponse
import com.novelrealm.client.model.QuoteCardResponse
import com.novelrealm.client.model.QuoteResponse
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.data.carddesign.toCard
import com.novelrealm.mobile.core.data.carddesign.toDesign
import com.novelrealm.mobile.core.data.quotecard.QuoteCard

/**
 * Where a quote card comes from: a quote already kept ([quoteId], and [postId] once published), or a selection of the
 * reader, whose quote the card editor keeps itself from [chapterId] and [anchor]. [design] is the card the server
 * keeps for the quote, drawn on the photo at [photoUrl] when it has one.
 */
data class CardSource(
    val passage: CardPassage,
    val quoteId: Long? = null,
    val postId: Long? = null,
    val chapterId: Long? = null,
    val anchor: CreateQuoteRequest? = null,
    val design: QuoteCard? = null,
    val photoUrl: String? = null,
    val cardUpdatedAt: String? = null,
) {
    /** The send sheet prints the same saved card as the gallery, even on a device without a local design. */
    fun messageShare(): MessageShareResponse? {
        val id = quoteId ?: return null
        val card = if (design != null && cardUpdatedAt != null) {
            QuoteCardResponse(design.toDesign(), photoUrl, cardUpdatedAt)
        } else null

        return passage.messageShare(id).copy(card = card)
    }

    companion object {
        fun of(quote: QuoteResponse) = saved(CardPassage.from(quote), quote.id, quote.publishedPostId, quote.card)

        fun of(post: SocialPostResponse): CardSource? = CardPassage.from(post)?.let { post.source(it) }

        internal fun tile(post: SocialPostResponse): CardSource = post.source(CardPassage.tile(post))

        private fun SocialPostResponse.source(passage: CardPassage) =
            saved(passage, content?.quoteId, id, content?.card)

        internal fun of(share: MessageShareResponse): CardSource? = CardPassage.from(share)?.let {
            saved(it, share.quoteId, null, share.card)
        }

        private fun saved(passage: CardPassage, quote: Long?, post: Long?, card: QuoteCardResponse?) =
            CardSource(passage, quote, post, design = card?.design?.toCard(), photoUrl = card?.photoUrl,
                cardUpdatedAt = card?.updatedAt)
    }
}
