package com.novelrealm.mobile.core.data.card.shown

import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.DirectMessageResponse
import com.novelrealm.client.model.QuoteResponse
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.data.passage.CardSource
import kotlinx.serialization.Serializable

/** What holds a card, and knows the place of its passage: the member's own quote, a post, or a message. */
@Serializable
sealed interface CardOrigin {
    @Serializable
    data class Quote(val id: Long) : CardOrigin

    @Serializable
    data class Post(val id: Long) : CardOrigin

    @Serializable
    data class Message(val conversationId: Long, val messageId: Long) : CardOrigin
}

/** Who quoted the passage, as their card names them. */
@Serializable
data class CardAuthor(val id: Long, val pseudo: String, val avatarUrl: String?, val deleted: Boolean = false) {
    companion object {
        /** Null for a post of the member's own. */
        fun of(post: SocialPostResponse): CardAuthor? =
            post.author.run { CardAuthor(id, pseudo, avatarUrl, deleted) }.takeUnless { post.mine }
    }
}

/** A card a screen opens in full: [author] is null on the member's own, and [date] is the day it was kept or sent. */
@Serializable
data class ShownCard(
    val source: CardSource,
    val origin: CardOrigin,
    val author: CardAuthor? = null,
    val date: String? = null,
) {
    /** The member's own card, while the quote it comes from is there: they can send it. */
    val shareable: Boolean get() = author == null && source.quoteId != null

    companion object {
        /** The card of a quote post, as the post keeps it; null for any other post, and while a veil hides it. */
        fun of(post: SocialPostResponse): ShownCard? = CardSource.of(post)?.let {
            ShownCard(it, CardOrigin.Post(post.id), CardAuthor.of(post), post.publishedAt)
        }

        /** The card the [message] shares, from its [sender]; null for the member's own message. */
        internal fun of(message: DirectMessageResponse, sender: DirectMemberResponse?): ShownCard? {
            val share = message.share
            val source = share?.let(CardSource::of) ?: return null
            val origin = source.postId?.let(CardOrigin::Post)
                ?: CardOrigin.Message(message.conversationId, message.id)
            val writer = if (origin is CardOrigin.Post) share.quoteAuthor else sender
            val author = writer?.let { CardAuthor(it.id, it.pseudo, it.avatarUrl, it.deleted) }

            return ShownCard(source, origin, author, message.createdAt)
        }

        /** A quote of the member's own, whose card is live. */
        fun of(quote: QuoteResponse) =
            ShownCard(CardSource.of(quote), CardOrigin.Quote(quote.id), date = quote.createdAt)
    }
}
