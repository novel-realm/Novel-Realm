package com.novelrealm.mobile.core.data.composer

import com.novelrealm.client.model.CreateSocialPostRequest
import com.novelrealm.client.model.GifResponse
import com.novelrealm.client.model.PostMediaRequest
import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.data.communitypick.LinkedBook
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.data.passage.CardSource
import com.novelrealm.mobile.core.ui.attachment.line.PhotoAttachment
import com.novelrealm.mobile.core.ui.bookcard.HeadingBook
import com.novelrealm.mobile.core.ui.novel.attachmentChapterLine
import java.util.UUID
import kotlinx.serialization.Serializable

/** A shared review or quote can cover other attachments. Only the visible post goes to the outbox. */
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
    val gif: GifResponse? = null,
    val mentions: Map<Long, String> = emptyMap(),
    val waitingForNetwork: Boolean = false,
) {
    internal fun keepUnsentEdits() = underNewKey().copy(earlierVersionPublished = true)

    /** The server published this post and removed it since: its key never publishes again. A review leaves as it is. */
    internal fun keepRemoved() = underNewKey().copy(removedSincePublished = reviewId == null)

    internal fun leaving(): PostDraft = when {
        reviewId != null -> copy(card = null, images = emptyList(), gif = null, book = null)
        card != null -> copy(images = emptyList(), gif = null, book = null)
        else -> this
    }

    internal fun staying(): PostDraft? {
        if (reviewId == null && card == null) return null

        return PostDraft(card = card.takeIf { reviewId != null }, images = images, gif = gif,
            book = book?.takeUnless { it.locked }).takeUnless { it.isEmpty }
    }

    /** Whether both posts carry the same quote or the same review. */
    internal fun shares(other: PostDraft): Boolean =
        (reviewId != null || card != null) && reviewId == other.reviewId && card?.quoteId == other.card?.quoteId

    internal fun withoutUploads() = copy(images = images.map { it.copy(mediaId = null) })

    /** The old key and uploaded media belong to the accepted post. Only a new, explicit send may reuse the files. */
    private fun underNewKey() = withoutUploads().copy(key = UUID.randomUUID().toString())

    private val media get() = card != null || images.isNotEmpty() || reviewId != null || gif != null

    val attached get() = media || book != null

    val isEmpty: Boolean get() = text.isBlank() && !attached

    val canPublish: Boolean get() = (text.isNotBlank() || media) && text.length <= MAX_TEXT

    /**
     * What the server receives: a card carries its own book, so the book goes only with words or images, by the
     * server's ids [link] of its novel and chapter. A post that is no spoiler leaves the flag out, as the app did
     * before it, so that the server reads a retry as the same request.
     */
    fun request(link: LinkedBook? = null): CreateSocialPostRequest = CreateSocialPostRequest(
        chapterId = link?.serverChapterId?.takeUnless { card != null || book?.wholeNovel != false },
        gifUrl = gif?.url,
        gifPreviewUrl = gif?.previewUrl,
        gifId = gif?.id?.takeIf(String::isNotBlank),
        gifWidth = gif?.width,
        gifHeight = gif?.height,
        mentionedUserIds = mentions.keys.toList().ifEmpty { null },
        media = images.mapNotNull { image -> image.mediaId?.let { PostMediaRequest(it, image.alt.ifBlank { null }) } }
            .ifEmpty { null },
        novelId = link?.serverNovelId?.takeUnless { card != null },
        quoteId = card?.quoteId,
        printId = card?.print?.id,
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
 * locks to its quote's chapter. A novel is linked whole until the member selects a chapter.
 */
@Serializable
data class DraftBook(
    val title: String,
    val cover: String? = null,
    val localNovelId: Long = 0,
    val localChapterId: Long? = null,
    val serverNovelId: Long? = null,
    val serverChapterId: Long? = null,
    val chapterNumber: Double? = null,
    val wholeNovel: Boolean = false,
    val locked: Boolean = false,
    val chapterTitle: String? = null,
    val author: String? = null,
) {
    /** The chapter of the phone the post hangs on, which veils it from the readers behind; null for the whole novel. */
    val veilingChapterId: Long? get() = localChapterId.takeUnless { wholeNovel }
}

/** A quote of the member, attached as its card: La Forge prints it, the server reads its text. */
@Serializable
data class DraftCard(val quoteId: Long, val passage: CardPassage, val print: CardPrint? = null) {
    constructor(quoteId: Long, source: CardSource) : this(quoteId, source.passage, source.print)

    val source get() = CardSource(passage, quoteId, print = print)
}

/**
 * A review of the member as the composer shows it, attached to the post that shares it: its stars and its words as they
 * were then, and the novel it is about, the server's [serverNovelId], as the phone names it.
 */
@Serializable
data class DraftReview(val serverNovelId: Long, val rating: Int, val body: String? = null, val title: String? = null,
    val cover: String? = null, val author: String? = null)

/**
 * A picture of the gallery, re-encoded on this device into [path], and the words a screen reader says for it. [mediaId]
 * is set once the server keeps it, so a retry never uploads it twice.
 */
@Serializable
data class DraftImage(val path: String, val width: Int, val height: Int, val alt: String = "",
    val mediaId: Long? = null)

fun DraftBook.heading(): HeadingBook {
    val chapter = if (wholeNovel) null else attachmentChapterLine(chapterTitle.orEmpty(), chapterNumber, short = true)

    return HeadingBook(title, cover, author, chapter)
}

fun DraftReview.heading(titleFallback: String) =
    HeadingBook(title ?: titleFallback, cover, author, rating = rating)

fun DraftImage.attachment() = PhotoAttachment(path, alt)
