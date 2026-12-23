package com.novelrealm.mobile.core.data.composer

import com.novelrealm.client.model.CreateSocialPostRequest
import com.novelrealm.client.model.PostMediaRequest
import com.novelrealm.mobile.core.data.communitypick.LinkedBook
import com.novelrealm.mobile.core.data.passage.CardPassage
import java.util.UUID
import kotlinx.serialization.Serializable

/**
 * The one post a member is writing: their words, at most one attachment (a card or up to [MAX_IMAGES] images), an
 * optional book, and whether they declare it a [spoiler]; or the review [reviewId] they share, which brings its own
 * book and shows in the composer as [review]: whatever else the draft carried waits behind it. [key] is born with the
 * draft and identifies its publication, so that a retry never posts twice.
 */
@Serializable
data class PostDraft(
    val key: String = UUID.randomUUID().toString(),
    val text: String = "",
    val book: DraftBook? = null,
    val card: DraftCard? = null,
    val images: List<DraftImage> = emptyList(),
    val spoiler: Boolean = false,
    val earlierVersionPublished: Boolean = false,
    val removedSincePublished: Boolean = false,
    val reviewId: Long? = null,
    val review: DraftReview? = null,
) {
    internal fun keepUnsentEdits() = underNewKey().copy(earlierVersionPublished = true)

    /** The server published this post and removed it since: its key never publishes again. A review leaves as it is. */
    internal fun keepRemoved() = underNewKey().copy(removedSincePublished = reviewId == null)

    /** What « Publier » sends: beside a review, the words and the mark alone. */
    internal fun leaving() = if (reviewId == null) this else copy(card = null, images = emptyList(), book = null)

    /** What the composer keeps once the post left: the attachment that waited behind its review, if any. */
    internal fun staying() =
        PostDraft(card = card, images = images, book = book).takeUnless { reviewId == null || it.isEmpty }

    internal fun withoutUploads() = copy(images = images.map { it.copy(mediaId = null) })

    /** The old key and uploaded media belong to the accepted post. Only a new, explicit send may reuse the files. */
    private fun underNewKey() = withoutUploads().copy(key = UUID.randomUUID().toString())

    /** Nothing worth keeping: no words and no attachment. A book alone is not a post. */
    val isEmpty: Boolean get() = text.isBlank() && card == null && images.isEmpty() && reviewId == null

    val canPublish: Boolean get() = !isEmpty && text.length <= MAX_TEXT

    /**
     * What the server receives: a card carries its own book, so the book goes only with words or images, by the
     * server's ids [link] of its novel and chapter. A post that is no spoiler leaves the flag out, as the app did
     * before it, so that the server reads a retry as the same request.
     */
    fun request(link: LinkedBook? = null): CreateSocialPostRequest = CreateSocialPostRequest(
        chapterId = link?.serverChapterId?.takeUnless { card != null || book?.wholeNovel != false },
        media = images.mapNotNull { image -> image.mediaId?.let { PostMediaRequest(it, image.alt.ifBlank { null }) } }
            .ifEmpty { null },
        novelId = link?.serverNovelId?.takeUnless { card != null },
        quoteId = card?.quoteId,
        reviewId = reviewId,
        spoiler = true.takeIf { spoiler },
        text = text.trim().ifBlank { null },
    )

    companion object {
        const val MAX_TEXT = 1_000
        const val COUNTER_FROM = 900
        const val MAX_IMAGES = 4
    }
}

/**
 * The book of a post: a novel of the phone, [localNovelId], and its chapter [localChapterId], which the post names by
 * the server's ids only when it leaves, or a quote's book, known by the server's [serverNovelId] alone, which a card
 * locks to its quote's chapter. [chapterNumber] and [chapterTitle] are those of the chapter it names, the last the
 * member read until they pick another, as far as they are known; [wholeNovel] alone widens the post to the novel,
 * which veils nobody.
 */
@Serializable
data class DraftBook(
    val title: String,
    val cover: String? = null,
    val localNovelId: Long = 0,
    val localChapterId: Long? = null,
    val serverNovelId: Long? = null,
    val chapterNumber: Double? = null,
    val wholeNovel: Boolean = false,
    val locked: Boolean = false,
    val chapterTitle: String? = null,
) {
    /** The chapter of the phone the post hangs on, which veils it from the readers behind; null for the whole novel. */
    val veilingChapterId: Long? get() = localChapterId.takeUnless { wholeNovel }
}

/** A quote of the member, attached as its card: La Forge prints it, the server reads its text. */
@Serializable
data class DraftCard(val quoteId: Long, val passage: CardPassage)

/**
 * A review of the member as the composer shows it, attached to the post that shares it: its stars and its words as they
 * were then, and the novel it is about, the server's [serverNovelId], as the phone names it.
 */
@Serializable
data class DraftReview(val serverNovelId: Long, val rating: Int, val body: String? = null, val title: String? = null,
    val cover: String? = null)

/**
 * A picture of the gallery, re-encoded on this device into [path], and the words a screen reader says for it. [mediaId]
 * is set once the server keeps it, so a retry never uploads it twice.
 */
@Serializable
data class DraftImage(val path: String, val width: Int, val height: Int, val alt: String = "",
    val mediaId: Long? = null)
