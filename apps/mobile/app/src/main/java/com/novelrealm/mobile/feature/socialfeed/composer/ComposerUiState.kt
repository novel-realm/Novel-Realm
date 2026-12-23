package com.novelrealm.mobile.feature.socialfeed.composer

import android.net.Uri
import com.novelrealm.client.model.ComposerContextResponse
import com.novelrealm.client.model.QuoteResponse
import com.novelrealm.client.model.UserResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.composer.DraftBook
import com.novelrealm.mobile.core.data.composer.DraftCard
import com.novelrealm.mobile.core.data.composer.DraftImage
import com.novelrealm.mobile.core.data.composer.DraftReview
import com.novelrealm.mobile.core.data.composer.PostDraft
import com.novelrealm.mobile.core.data.communitypick.PickChapter
import com.novelrealm.mobile.core.data.communitypick.PickNovel
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.novel.chapterLine
import com.novelrealm.mobile.core.ui.novel.formatChapterNumber
import com.novelrealm.mobile.feature.socialfeed.composertools.AudienceLine
import com.novelrealm.mobile.feature.socialfeed.composertools.BookCardLine

enum class ComposerSheet { Book, Cards, Chapter }

/**
 * The composer: the draft, the member's own face and name beside it, whether they accepted the rules and may post
 * images, the sheet open, and what those sheets list, read on the phone (decision D13): the novels read last
 * ([recent], one row per novel), the novels the [query] finds, the quotes, and the chapters of the novel named.
 * [opened] once the kept draft was read from the phone, before which nothing can be written over it; [loaded] once the
 * server answered, so that the field takes the keyboard only after the rules; [closed] once the post left.
 */
data class ComposerUiState(
    val draft: PostDraft = PostDraft(),
    val context: ComposerContextResponse? = null,
    val sheet: ComposerSheet? = null,
    val novels: List<PickNovel> = emptyList(),
    val quotes: List<QuoteResponse>? = null,
    val encoding: Boolean = false,
    val message: UiText? = null,
    val closed: Boolean = false,
    val me: UserResponse? = null,
    val loaded: Boolean = false,
    val recent: List<PickNovel>? = null,
    val query: String = "",
    val chapters: List<PickChapter>? = null,
    val opened: Boolean = false,
) {
    val canPublish: Boolean get() = draft.canPublish && !encoding

    private val sharesReview: Boolean get() = draft.reviewId != null

    /** « Photo »: not with a card or a review, nor past four images. */
    val canAddImages: Boolean get() = draft.card == null && !sharesReview &&
        draft.images.size < PostDraft.MAX_IMAGES && !encoding

    /** « Carte »: not with images nor a review. */
    val canAddCard: Boolean get() = draft.images.isEmpty() && !sharesReview && !encoding

    /** « Roman »: not with a card, which holds the book to its quote's chapter, nor a review, which brings its own. */
    val canAnchor: Boolean get() = draft.card == null && !sharesReview

    /** After the image budget is exhausted: Photo then says so, without opening the gallery for nothing. */
    val imagesAllowed: Boolean get() = context?.imagesAllowed != false

    /** The card of the novel under the words; a quote's card and a review show their book already. */
    val bookCard: BookCardLine? get() = draft.book?.takeIf { canAnchor }?.let {
        BookCardLine(it.title, it.cover, bookLine(it))
    }

    /** One quiet line under the post says who will see it: nobody else while declared a spoiler, else the readers. */
    val audience: AudienceLine? get() = when {
        draft.spoiler -> AudienceLine(UiText.Resource(R.string.feed_spoiler_audience), declared = true)
        else -> draft.book?.takeUnless { it.wholeNovel || sharesReview }?.let { AudienceLine(chapterAudience(it)) }
    }

    /** The novels the sheet lists: those read last while nothing is typed, else those the search finds. */
    val linkable: List<PickNovel>? get() = novels.takeIf { query.isNotBlank() || recent?.isEmpty() == true }
}

/** « Ch. 9 · Le phare », « Ch. 9 » without its title, « Prologue » without a number, « Roman entier » once chosen. */
internal fun bookLine(book: DraftBook): UiText =
    if (book.wholeNovel) UiText.Resource(R.string.ui_chapter_whole_novel_label)
    else chapterLine(book.chapterTitle.orEmpty(), book.chapterNumber, short = true)

private fun chapterAudience(book: DraftBook): UiText = book.chapterNumber?.let {
    UiText.Resource(R.string.feed_spoiler_chapter_audience, listOf(formatChapterNumber(it)))
} ?: UiText.Resource(R.string.feed_spoiler_unnumbered_chapter_audience)

sealed interface ComposerAction {
    data class Write(val text: String) : ComposerAction
    data class AddImages(val uris: List<Uri>) : ComposerAction
    data class RemoveImage(val index: Int) : ComposerAction
    data class PickCard(val quote: QuoteResponse) : ComposerAction
    data object RemoveCard : ComposerAction
    data object RemoveReview : ComposerAction
    data class PickBook(val novel: PickNovel) : ComposerAction
    data object RemoveBook : ComposerAction

    /** A chapter of the novel named, or null for the whole novel. */
    data class PickChapter(val chapter: com.novelrealm.mobile.core.data.communitypick.PickChapter?) :
        ComposerAction
    data object ToggleSpoiler : ComposerAction
    data class Open(val sheet: ComposerSheet?) : ComposerAction
    data class SearchNovels(val query: String) : ComposerAction
    data object Publish : ComposerAction
    data object ClearMessage : ComposerAction
}

/** The card of a quote, which replaces any image or review and fixes the book to the quote's chapter. */
internal fun PostDraft.withCard(quoteId: Long, passage: CardPassage): PostDraft = withoutReview().copy(
    card = DraftCard(quoteId, passage), images = emptyList(),
    book = DraftBook(passage.novel, passage.cover, serverNovelId = passage.novelId,
        chapterNumber = passage.chapter.toDouble(), locked = true, chapterTitle = passage.chapterTitle),
)

/** A quote's server-only book cannot supply a chapter once the quote is no longer sent. */
internal fun PostDraft.withoutCard(): PostDraft =
    copy(card = null, book = book?.takeIf { it.localNovelId > 0 }?.copy(locked = false))

/** A review of the member, in place of the one attached before; the card, images and book wait behind it. */
internal fun PostDraft.withReview(id: Long, review: DraftReview): PostDraft = copy(reviewId = id, review = review)

internal fun PostDraft.withoutReview(): PostDraft = copy(reviewId = null, review = null)

/** A novel of the phone, at the chapter the member read last, or the whole of it when they read none. */
internal fun PostDraft.withBook(novel: PickNovel): PostDraft {
    if (card != null) return this

    val read = novel.lastRead

    return copy(book = DraftBook(novel.title, novel.cover, novel.novelId, read?.chapterId, novel.serverNovelId,
        read?.number, wholeNovel = read == null, chapterTitle = read?.name))
}

/** Another chapter of the novel named, or the whole novel when [chapter] is null; a card's book does not move. */
internal fun PostDraft.withChapter(chapter: PickChapter?): PostDraft {
    val current = book?.takeUnless { it.locked } ?: return this
    val picked = chapter?.let {
        current.copy(localChapterId = it.chapterId, chapterNumber = it.number, chapterTitle = it.name,
            wholeNovel = false)
    } ?: current.copy(wholeNovel = true)

    return copy(book = picked)
}

/** New images after those already there, at most four; they replace a card. */
internal fun PostDraft.withImages(added: List<DraftImage>): PostDraft =
    withoutCard().copy(images = (images + added).take(PostDraft.MAX_IMAGES))

/** Why the post does not hold all the pictures chosen: a gallery without a limit gives more than it takes. */
internal fun imagesNotice(unread: Int, left: Int): UiText? = when {
    unread > 0 -> UiText.Resource(R.string.feed_image_read_failed_message)
    left > 0 -> UiText.Plural(R.plurals.feed_images_left_out_message, left, listOf(PostDraft.MAX_IMAGES, left))
    else -> null
}
