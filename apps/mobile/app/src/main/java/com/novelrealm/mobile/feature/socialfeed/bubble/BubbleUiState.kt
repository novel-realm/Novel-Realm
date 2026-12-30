package com.novelrealm.mobile.feature.socialfeed.bubble

import android.net.Uri
import com.novelrealm.client.model.ComposerContextResponse
import com.novelrealm.client.model.GifResponse
import com.novelrealm.client.model.QuoteResponse
import com.novelrealm.client.model.SocialPostKind
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.composer.DraftBook
import com.novelrealm.mobile.core.data.composer.DraftCard
import com.novelrealm.mobile.core.data.composer.DraftImage
import com.novelrealm.mobile.core.data.composer.DraftReview
import com.novelrealm.mobile.core.data.composer.PostDraft
import com.novelrealm.mobile.core.data.composer.heading
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.attachment.drawer.SelectedChapter
import com.novelrealm.mobile.core.ui.attachment.drawer.SelectedNovel
import com.novelrealm.mobile.core.ui.avatar.AvatarIdentity
import com.novelrealm.mobile.core.ui.bookcard.HeadingBook
import com.novelrealm.mobile.core.ui.gifpicker.picker.GifPickerAction
import com.novelrealm.mobile.core.ui.gifpicker.picker.GifPickerUiState
import com.novelrealm.mobile.core.ui.mention.findMentionSpans
import com.novelrealm.mobile.core.ui.mentionpicker.MentionSuggestionsUiState
import kotlinx.serialization.Serializable

internal enum class BubbleSheet { Book, Cards, Chapter, Gif }

internal enum class BubbleStage { Disc, Bar, Writing, Full }

internal data class BubbleUiState(
    val draft: PostDraft = PostDraft(),
    val context: ComposerContextResponse? = null,
    val sheet: BubbleSheet? = null,
    val picker: GifPickerUiState = GifPickerUiState(),
    val suggestions: MentionSuggestionsUiState = MentionSuggestionsUiState.Closed,
    val encoding: Boolean = false,
    val message: UiText? = null,
    val author: AvatarIdentity = AvatarIdentity(null, null, null),
    val active: Boolean = false,
    val ready: Boolean = false,
    val full: Boolean = false,
    val publishing: Boolean = false,
    val published: Boolean = false,
    val entry: BubbleNavigation.Entry = BubbleNavigation.Feed,
    val owner: String? = null,
) {
    val reopening get() = if (active) BubbleAction.Start(entry, full, sheet, owner) else null
    val correcting = ready && entry is BubbleNavigation.Outbox
    val original: SocialPostResponse? = if (ready) (entry as? BubbleNavigation.Edit)?.post else null

    val stage get() = when {
        !active -> BubbleStage.Disc
        full -> BubbleStage.Full
        original == null && draft.isEmpty && !encoding -> BubbleStage.Bar
        else -> BubbleStage.Writing
    }

    val canPublish get() = draft.canPublish && !encoding && !publishing

    val editing get() = original != null
    val canAnchor get() = draft.card == null && draft.reviewId == null &&
        (original == null || original.kind == SocialPostKind.NOTE)
    val canAddImages get() = !editing && canAnchor && draft.gif == null && draft.images.size < PostDraft.MAX_IMAGES &&
        !encoding
    val canAddGif get() = !editing && canAnchor && draft.images.isEmpty() && !encoding
    val canAddCard get() = !editing && (draft.card != null || canAddGif && draft.gif == null) && draft.reviewId == null
    val imagesAllowed get() = context?.imagesAllowed != false

    fun attaching(card: DraftCard): PostDraft = if (canAddCard) draft.withCard(card) else draft

    fun attaching(action: BubbleAction): PostDraft = when {
        action is BubbleAction.PickGif && canAddGif -> draft.copy(gif = action.gif)
        action == BubbleAction.RemoveCard && !editing -> draft.withoutCard()
        action == BubbleAction.RemoveReview && !editing -> draft.withoutReview()
        action == BubbleAction.ToggleSpoiler -> draft.copy(spoiler = !draft.spoiler)
        canAnchor -> anchored(action)
        else -> draft
    }

    private fun anchored(action: BubbleAction): PostDraft = when (action) {
        is BubbleAction.PickBook -> draft.withBook(action.novel)
        BubbleAction.RemoveBook -> draft.copy(book = null)
        is BubbleAction.PickChapter -> draft.withChapter(action.chapter)
        else -> draft
    }

    val bookCard: HeadingBook? get() = draft.book?.takeIf { canAnchor }?.heading()
}

internal sealed interface BubbleAction {
    @Serializable
    data class Start(val entry: BubbleNavigation.Entry, val full: Boolean = false, val sheet: BubbleSheet? = null,
        val owner: String? = null) : BubbleAction
    data object Settled : BubbleAction
    data class Picker(val action: GifPickerAction) : BubbleAction
    data class Write(val text: String, val mentions: Map<Long, String>? = null,
        val caret: Int = text.length) : BubbleAction
    data class DismissSuggestions(val caret: Int) : BubbleAction
    data class AddImages(val uris: List<Uri>) : BubbleAction
    data class RemoveImage(val index: Int) : BubbleAction
    data class PickCard(val quote: QuoteResponse) : BubbleAction
    data object RemoveCard : BubbleAction
    data object RemoveReview : BubbleAction
    data class PickBook(val novel: SelectedNovel) : BubbleAction
    data object RemoveBook : BubbleAction

    /** A chapter of the novel named, or null for the whole novel. */
    data class PickChapter(val chapter: SelectedChapter?) : BubbleAction
    data object ToggleSpoiler : BubbleAction
    data class Open(val sheet: BubbleSheet?) : BubbleAction
    data class PickGif(val gif: GifResponse?) : BubbleAction
    data class Resize(val full: Boolean) : BubbleAction
    data object CancelEdit : BubbleAction
    data object Close : BubbleAction
    data object Publish : BubbleAction
    data object ClearMessage : BubbleAction
}

/** Keep the underlying novel and photos in the draft until the quote is removed or published. */
internal fun PostDraft.withCard(card: DraftCard): PostDraft = withoutReview().copy(card = card)

/** A quote's server-only book cannot supply a chapter once the quote is no longer sent. */
internal fun PostDraft.withoutCard(): PostDraft =
    copy(card = null, book = book?.takeIf { it.localNovelId > 0 }?.copy(locked = false))

internal fun PostDraft.withReview(id: Long, review: DraftReview): PostDraft = copy(reviewId = id, review = review)

internal fun PostDraft.withoutReview(): PostDraft = copy(reviewId = null, review = null)

internal fun PostDraft.withBook(novel: SelectedNovel): PostDraft {
    if (card != null || reviewId != null) return this

    return copy(book = DraftBook(novel.title, novel.cover, novel.novelId, serverNovelId = novel.serverNovelId,
        wholeNovel = true, author = novel.author))
}

internal fun PostDraft.withChapter(chapter: SelectedChapter?): PostDraft {
    val current = book?.takeUnless { it.locked || card != null || reviewId != null } ?: return this
    val picked = chapter?.let {
        current.copy(localChapterId = it.chapterId, chapterNumber = it.number, chapterTitle = it.name,
            wholeNovel = false)
    } ?: current.copy(wholeNovel = true, localChapterId = null, chapterNumber = null, chapterTitle = null)

    return copy(book = picked.copy(serverChapterId = null))
}

internal fun PostDraft.written(action: BubbleAction.Write): PostDraft {
    val selected = action.mentions ?: mentions
    val matches = findMentionSpans(action.text, selected).mapTo(mutableSetOf()) { it.userId }

    return copy(text = action.text, mentions = selected.filterKeys { it in matches })
}

internal fun PostDraft.withImages(added: List<DraftImage>): PostDraft =
    copy(images = (images + added).take(PostDraft.MAX_IMAGES))

internal fun imagesNotice(unread: Int, left: Int): UiText? = when {
    unread > 0 -> UiText.Resource(R.string.feed_image_read_failed_message)
    left > 0 -> UiText.Plural(R.plurals.feed_images_left_out_message, left, listOf(PostDraft.MAX_IMAGES, left))
    else -> null
}
