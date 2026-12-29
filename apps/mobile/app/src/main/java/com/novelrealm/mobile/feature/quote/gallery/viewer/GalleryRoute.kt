package com.novelrealm.mobile.feature.quote.gallery.viewer

import android.content.Intent
import androidx.navigation3.runtime.NavKey
import com.novelrealm.client.model.MessageShareResponse
import com.novelrealm.client.model.NovelRefResponse
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.data.cardprint.thumbnail.QuoteThumbnails
import com.novelrealm.mobile.core.data.communitybook.CommunityNovel
import com.novelrealm.mobile.core.data.communitybook.bookRefJson
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.data.passage.CardSource
import com.novelrealm.mobile.core.data.quotecard.CardMediaRepository
import com.novelrealm.mobile.core.data.quotecard.QuoteCard
import com.novelrealm.mobile.core.ui.activity.photos
import com.novelrealm.mobile.core.ui.avatar.identity
import com.novelrealm.mobile.core.ui.bookcard.displayNumber
import com.novelrealm.mobile.feature.quote.gallery.export.GalleryExport
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer

/** What the viewer shows, one at a time: a quote card, or an image of a post. */
@Serializable
sealed interface GalleryItem {
    /**
     * A quote card: its passage, its quote and its publication when known, the pseudo that signs it, and the design
     * the server keeps, drawn on the photo at [photoUrl] when it has one.
     */
    @Serializable
    @SerialName("card")
    data class Card(
        val passage: CardPassage,
        val quoteId: Long? = null,
        val postId: Long? = null,
        val signature: String? = null,
        val design: QuoteCard? = null,
        val photoUrl: String? = null,
        val cardUpdatedAt: String? = null,
    ) : GalleryItem {
        fun source() = CardSource(passage, quoteId, postId, design = design, photoUrl = photoUrl,
            cardUpdatedAt = cardUpdatedAt)
    }

    /** An image of a post, with what the top bar names it by: its author, and its book or its date. */
    @Serializable
    @SerialName("image")
    data class Image(
        val url: String,
        val alt: String? = null,
        val author: String?,
        val publishedAt: String,
        val novelId: Long? = null,
        val bookLabel: String? = null,
        val chapterNumber: Double? = null,
        val novelRef: NovelRefResponse? = null,
    ) : GalleryItem
}

/** How the route writes its items. */
val ITEMS = ListSerializer(GalleryItem.serializer())

/** Where the viewer opens from: a profile’s “Quotes”, which leads on to a card’s post, or a post itself. */
enum class GalleryOrigin { PROFILE, POST }

/**
 * The cards or the images of a post or a profile, full screen. [items] is the JSON of the [GalleryItem]s, [index] the
 * one tapped; [account] is the member's own, `id/<id>`, when the cards are theirs, whose saved designs apply and who
 * may change them, and null otherwise.
 */
@Serializable
data class GalleryRoute(val items: String, val index: Int, val account: String?, val origin: GalleryOrigin) : NavKey {
    internal fun withoutQuote(id: Long, page: Int?): GalleryRoute? {
        val cards = bookRefJson.decodeFromString(ITEMS, items)
        val removed = cards.indexOfFirst { it is GalleryItem.Card && it.quoteId == id }

        if (removed < 0) return this

        val shown = page ?: index
        val remaining = cards.filterIndexed { place, _ -> place != removed }

        return of(remaining, if (removed < shown) shown - 1 else shown, account, origin)
            .takeIf { remaining.isNotEmpty() }
    }

    companion object {
        fun of(items: List<GalleryItem>, index: Int, account: String?, origin: GalleryOrigin) = GalleryRoute(
            bookRefJson.encodeToString(ITEMS, items),
            index.coerceIn(0, (items.size - 1).coerceAtLeast(0)), account, origin,
        )

        /**
         * The viewer on the card of a quote post, or on its images from the one at [index]; the member's own post
         * opens with their account, whose saved designs apply and whom “Edit” leads to the Forge.
         */
        fun post(post: SocialPostResponse, index: Int): GalleryRoute? {
            val items = postItems(post)

            return items.takeIf { it.isNotEmpty() }
                ?.let { of(it, index, "id/${post.author.id}".takeIf { post.mine }, GalleryOrigin.POST) }
        }

        /** The cards of a profile's grid, [ownerId] being the member's own id when the profile is theirs. */
        fun cards(cards: List<CardSource>, index: Int, ownerId: Long?, pseudo: String) = of(
            cards.map { it.card(pseudo) }, index,
            ownerId?.let { "id/$it" }, GalleryOrigin.PROFILE,
        )
    }
}

/** What the viewer shows of a post: the card of a quote, else its images. */
internal fun postItems(post: SocialPostResponse): List<GalleryItem> {
    val source = CardSource.of(post)

    return if (source != null) listOf(source.card(post.author.identity.pseudo)) else post.images()
}

private fun CardSource.card(signature: String?) =
    GalleryItem.Card(passage, quoteId, postId, signature, design, photoUrl, cardUpdatedAt)

/** The images of a post, named by their author and by their book, « Shadow Slave · Ch. 12 », when it has one. */
private fun SocialPostResponse.images(): List<GalleryItem> {
    return content?.photos.orEmpty().map {
        GalleryItem.Image(it.url, it.alt, author.identity.pseudo, publishedAt, book?.novelId, book?.title,
            book?.displayNumber?.toDouble(), book?.novelRef)
    }
}

/**
 * Where the viewer leads: back, to La Forge on a card of the member, to a card's post, to a novel's page, and to
 * “Send in a message” for a quote of the member.
 */
data class GalleryNavigation(
    val onBack: () -> Unit,
    val onEdit: (CardSource) -> Unit,
    val onOpenPost: (Long) -> Unit,
    val onOpenNovel: (CommunityNovel) -> Unit,
    val onPage: (Int) -> Unit,
    val onSendTo: (MessageShareResponse) -> Unit = {},
) {
    /**
     * What the viewer does to a whole post without opening it, for the Feed’s share icon and its “Download” action: the
     * share sheet of its card or of all its images at full size, and saving them in the phone's gallery. [account] is
     * the member's own, `id/<id>`, whose saved designs apply to their own cards.
     */
    class PostExport(media: CardMediaRepository, account: String?) {
        private val own = GalleryExport(media, QuoteThumbnails.create(media, account))
        private val others = GalleryExport(media, QuoteThumbnails.create(media, null))

        suspend fun share(post: SocialPostResponse): Intent? = export(post).shareAll(postItems(post))

        suspend fun save(post: SocialPostResponse): Boolean = export(post).saveAll(postItems(post))

        private fun export(post: SocialPostResponse) = if (post.mine) own else others
    }
}
