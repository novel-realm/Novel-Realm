package com.novelrealm.mobile.feature.quote.gallery.viewer

import android.content.Intent
import android.graphics.Bitmap
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.communitybook.CommunityNovel
import com.novelrealm.mobile.core.data.quotecard.CardRatio
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.feature.quote.stage.aspect

/** What can be done with the item shown: the four of the bottom row, then the post of a profile's card. */
internal enum class GalleryCommand { SHARE, SEND, SAVE, NOVEL, EDIT, POST }

/** The notices of the viewer, each shown once. */
internal enum class GalleryNotice(val message: UiText) {
    SAVE_FAILED(UiText.Resource(R.string.quote_gallery_save_failed_message)),
    SHARE_FAILED(UiText.Resource(R.string.quote_card_share_failed_message)),
}

/**
 * The viewer: its [items] in order, the one shown, and the prints of the cards shown and their neighbours, a null
 * print standing for a card that could not be printed. [ratios] are those the cards print at, null for an image, once
 * read, for a card to keep its place while it prints. [mine] when the cards are the member's own; [busy] is the
 * command under way, [send] the share sheet to start once; [notices] counts the notices, each shown once.
 */
internal data class GalleryUiState(
    val items: List<GalleryItem>,
    val index: Int,
    val mine: Boolean,
    val origin: GalleryOrigin,
    val prints: Map<Int, Bitmap?> = emptyMap(),
    val ratios: List<CardRatio?> = emptyList(),
    val busy: GalleryCommand? = null,
    val send: Intent? = null,
    val notice: GalleryNotice? = null,
    val notices: Int = 0,
) {
    val current: GalleryItem? get() = items.getOrNull(index)

    val commands: List<GalleryCommand> get() = commands(current, mine, origin)

    /** The width over the height of the card at [page], the default card's until its ratio is read. */
    fun aspect(page: Int): Float = (ratios.getOrNull(page) ?: CardRatio.PORTRAIT).aspect
}

/**
 * Everyone shares and downloads; a card, or an image whose post has a book, leads to its novel; the member changes
 * their own cards; a card of a profile leads to its post, which a card opened from its post does not need.
 */
internal fun commands(item: GalleryItem?, mine: Boolean, origin: GalleryOrigin): List<GalleryCommand> {
    item ?: return emptyList()

    val card = item as? GalleryItem.Card
    val novel = item.novel()

    return buildList {
        add(GalleryCommand.SHARE)

        if (mine && card?.quoteId != null) add(GalleryCommand.SEND)
        add(GalleryCommand.SAVE)

        if (novel != null) add(GalleryCommand.NOVEL)

        if (mine && card?.quoteId != null) add(GalleryCommand.EDIT)

        if (origin == GalleryOrigin.PROFILE && card?.postId != null) add(GalleryCommand.POST)
    }
}

/** The novel an item leads to, if any. */
internal fun GalleryItem.novel(): CommunityNovel? = when (this) {
    is GalleryItem.Card -> passage.novelId.takeIf { it > 0 }?.let { CommunityNovel(it, passage.novelRef) }
    is GalleryItem.Image -> novelId?.let { CommunityNovel(it, novelRef) }
}

/**
 * The neighbours of [index] that stay printed, in the order they print: the item shown first, then the next one, which
 * a swipe reaches most often, then the previous one.
 */
internal fun neighbours(index: Int, count: Int): List<Int> =
    listOf(index, index + 1, index - 1).filter { it in 0 until count }
