package com.novelrealm.mobile.feature.gallery.viewer

import android.content.Intent
import android.net.Uri
import androidx.navigation3.runtime.NavKey
import com.novelrealm.client.model.NovelRefResponse
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.data.card.prints.media.CardMediaRepository
import com.novelrealm.mobile.core.data.communitybook.CommunityNovel
import com.novelrealm.mobile.core.data.communitybook.bookRefJson
import com.novelrealm.mobile.core.ui.activity.photos
import com.novelrealm.mobile.core.ui.avatar.identity
import com.novelrealm.mobile.core.ui.bookcard.displayNumber
import com.novelrealm.mobile.feature.gallery.export.GalleryExport
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer

/** An image of a post, with what the top bar names it by: its author, and its book or its date. */
@Serializable
data class GalleryItem(
    val url: String,
    val alt: String? = null,
    val author: String?,
    val publishedAt: String,
    val novelId: Long? = null,
    val bookLabel: String? = null,
    val chapterNumber: Double? = null,
    val novelRef: NovelRefResponse? = null,
) {
    /** The novel of the post, if any. */
    internal val novel: CommunityNovel? get() = novelId?.let { CommunityNovel(it, novelRef) }
}

/** How the route writes its items. */
private val ITEMS = ListSerializer(GalleryItem.serializer())

/** The images of a post, full screen: [items] is the JSON of the [GalleryItem]s, [index] the one tapped. */
@Serializable
data class GalleryRoute(val items: String, val index: Int) : NavKey {
    internal fun shown(): List<GalleryItem> = bookRefJson.decodeFromString(ITEMS, items)

    companion object {
        fun of(items: List<GalleryItem>, index: Int) =
            GalleryRoute(bookRefJson.encodeToString(ITEMS, items), index.coerceIn(0, maxOf(0, items.lastIndex)))

        /** The images of a post from the one at [index], or null when it has none. */
        fun post(post: SocialPostResponse, index: Int): GalleryRoute? =
            postItems(post).takeIf { it.isNotEmpty() }?.let { of(it, index) }
    }
}

internal fun postItems(post: SocialPostResponse): List<GalleryItem> = post.content?.photos.orEmpty().map {
    GalleryItem(it.url, it.alt, post.author.identity.pseudo, post.publishedAt, post.book?.novelId, post.book?.title,
        post.book?.displayNumber?.toDouble(), post.book?.novelRef)
}

/** Where the viewer leads: back, and to a novel's page. */
data class GalleryNavigation(val onBack: () -> Unit, val onOpenNovel: (CommunityNovel) -> Unit) {
    /**
     * What the viewer does to a whole post without opening it, for the Feed’s share icon and its “Download” action: the
     * share sheet of all its images at full size, and saving them in the phone's gallery.
     */
    class PostExport(media: CardMediaRepository) {
        private val export = GalleryExport(media)

        suspend fun share(post: SocialPostResponse): Intent? = export.share(postItems(post))

        suspend fun save(post: SocialPostResponse, document: Uri?): Boolean = export.save(postItems(post), document)
    }
}
