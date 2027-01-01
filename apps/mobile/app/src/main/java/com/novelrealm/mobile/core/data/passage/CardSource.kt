package com.novelrealm.mobile.core.data.passage

import com.novelrealm.client.model.MessageShareResponse
import com.novelrealm.client.model.QuoteResponse
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.data.card.prints.image.excerpt
import com.novelrealm.mobile.core.data.card.prints.image.live
import com.novelrealm.mobile.core.data.card.prints.image.toCardPrint
import com.novelrealm.mobile.core.data.language.writtenIn
import kotlinx.serialization.Serializable

/** The words a post can copy even when the book can no longer be opened. */
internal val SocialPostResponse.printedQuote: String?
    get() = content?.run { print?.toCardPrint().excerpt(quotedText, book?.novelRef?.writtenIn) }

/** A quote and the print to show or attach, with an optional link to its publication. */
@Serializable
data class CardSource(
    val passage: CardPassage,
    val quoteId: Long? = null,
    val postId: Long? = null,
    val print: CardPrint? = null,
    val spoiler: Boolean = false,
) {
    internal val excerpt: String? get() = print.excerpt(passage.original, passage.novelRef?.writtenIn)

    /** With the card this phone holds, when it is newer than the one the server gave. */
    fun live(held: CardPrint?): CardSource = copy(print = held.live(print))

    /** The share a message carries for a quote of the member's own, null while the server does not know the quote. */
    fun messageShare(): MessageShareResponse? = quoteId?.let(passage::messageShare)

    companion object {
        fun of(quote: QuoteResponse) =
            CardSource(CardPassage.from(quote), quote.id, quote.publishedPostId, quote.print?.toCardPrint())

        fun of(post: SocialPostResponse): CardSource? = CardPassage.from(post)?.let { post.source(it) }

        internal fun tile(post: SocialPostResponse): CardSource = post.source(CardPassage.tile(post))

        private fun SocialPostResponse.source(passage: CardPassage) =
            CardSource(passage, content?.quoteId, id, content?.print?.toCardPrint())

        /** The card a message shares, with the [print] it leaves with while the server has not answered. */
        internal fun of(share: MessageShareResponse, print: CardPrint? = null): CardSource? =
            CardPassage.from(share)?.let {
                CardSource(it, share.quoteId, share.quotePostId, print ?: share.print?.toCardPrint(), share.spoiler)
            }
    }
}
