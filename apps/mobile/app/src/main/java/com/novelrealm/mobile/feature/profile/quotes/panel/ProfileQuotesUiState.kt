package com.novelrealm.mobile.feature.profile.quotes.panel

import android.content.Intent
import android.graphics.Bitmap
import com.novelrealm.client.model.QuoteResponse
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.data.passage.CardSource
import com.novelrealm.mobile.core.data.quotecard.QuoteCard
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.veil.NrVeilReason
import com.novelrealm.mobile.core.designsystem.veil.NrVeilUiState
import com.novelrealm.mobile.core.ui.noticequeue.PendingCommit
import com.novelrealm.mobile.core.ui.noticequeue.keys
import com.novelrealm.mobile.feature.profile.paging.ProfilePage
import com.novelrealm.mobile.feature.profile.quotes.actions.QuoteCommand
import com.novelrealm.mobile.feature.profile.quotes.actions.QuoteFacts

/** “All” lists every saved quote of the owner; “Published” lists the quotes visitors see. */
enum class QuoteSegment { All, Published }

/**
 * A quote of the grid. A [saved] quote, in “All”, has the quote's [id]; a publication, in “Published”,
 * the publication's. [postId] is set once the quote is published. A publication past the viewer's progress
 * arrives [spoilerHidden], without its text; a quote its owner marked as a [spoiler] stays veiled for a visitor until
 * revealed. [design] is the card the server keeps for the quote, drawn on the photo at [photoUrl] when it has one.
 */
data class QuoteTile(
    val id: Long,
    val passage: CardPassage,
    val quoteId: Long?,
    val postId: Long?,
    val saved: Boolean,
    val spoilerHidden: Boolean = false,
    val spoiler: Boolean = false,
    val design: QuoteCard? = null,
    val photoUrl: String? = null,
    val takenDown: Boolean = false,
    val cardUpdatedAt: String? = null,
    val postUpdatedAt: String? = null,
) {
    val key: String get() = if (saved) "quote/$id" else "post/$id"
    internal val revealKey = "$key/$spoiler/$postUpdatedAt"

    internal fun withRevealedContent(open: QuoteTile): QuoteTile =
        if (spoilerHidden && revealKey == open.revealKey) open else this

    fun source() = CardSource(passage, quoteId, postId, design = design, photoUrl = photoUrl,
        cardUpdatedAt = cardUpdatedAt)

    fun facts(pinned: Boolean) =
        QuoteFacts(published = postId != null, pinned = pinned, quote = quoteId != null, spoiler = spoiler)

    companion object {
        fun of(quote: QuoteResponse): QuoteTile {
            val source = CardSource.of(quote)

            return QuoteTile(quote.id, source.passage, source.quoteId, source.postId, saved = true,
                spoiler = quote.spoiler, design = source.design, photoUrl = source.photoUrl,
                cardUpdatedAt = source.cardUpdatedAt)
        }

        fun of(post: SocialPostResponse): QuoteTile {
            val source = CardSource.tile(post)

            return QuoteTile(post.id, source.passage, source.quoteId, source.postId, false, post.spoilerHidden,
                post.spoiler, source.design, source.photoUrl, takenDown = post.mine && post.takenDown && !post.deleted,
                cardUpdatedAt = source.cardUpdatedAt, postUpdatedAt = post.updatedAt)
        }
    }
}

/**
 * The grid of a profile's quotes. [selection] holds the keys of the tiles picked, the pinned one included, in either
 * segment; [send] is the share sheet of a card to start once.
 */
data class ProfileQuotesUiState(
    val owner: Boolean = false,
    val segment: QuoteSegment = QuoteSegment.Published,
    val page: ProfilePage<QuoteTile> = ProfilePage(),
    val pinned: QuoteTile? = null,
    val cards: Map<String, Bitmap> = emptyMap(),
    val unprinted: Set<String> = emptySet(),
    val selection: Set<String> = emptySet(),
    val removals: List<PendingCommit<QuoteTile>> = emptyList(),
    /** The keys of the tiles marked as spoilers that the visitor revealed. */
    val unveiled: Set<String> = emptySet(),
    val message: UiText? = null,
    val send: Intent? = null,
    /** Counts the edits that changed the profile's counts, which the profile then reads again. */
    val edits: Int = 0,
) {
    val selecting: Boolean get() = selection.isNotEmpty()

    private val removed: Set<Long> get() = removals.keys().mapTo(mutableSetOf()) { it.removalId }

    val tiles: List<QuoteTile> get() {
        val gone = removed
        val pinnedPost = pinned?.postId

        return page.items.filter { it.removalId !in gone && (pinnedPost == null || it.postId != pinnedPost) }
    }

    /** The grid in its order: the pinned card first, a tile like the others, then the rest. */
    val ordered: List<QuoteTile> get() = listOfNotNull(pinned?.takeIf { it.removalId !in removed }) + tiles

    val selected: List<QuoteTile> get() = ordered.filter { it.key in selection }

    val empty: Boolean get() = page.empty && pinned == null

    /** The first page loads with nothing to keep on screen; a pull over the cards keeps them instead. */
    val firstPageLoading: Boolean get() = page.loading && !page.refreshing && page.items.isEmpty()

    val emptyMessage: Int get() = if (owner && segment == QuoteSegment.Published)
        R.string.profile_published_quotes_empty else R.string.profile_quotes_empty

    /** The veil of a tile, null once it shows: the owner's quotes never wear one. */
    fun veil(tile: QuoteTile): NrVeilReason? =
        NrVeilUiState(tile.spoilerHidden, tile.spoiler, owner, tile.revealKey in unveiled).reason
}

/** The pinned card becomes [tile], first of the grid, with the print its tile already has. */
internal fun ProfileQuotesUiState.pinning(tile: QuoteTile): ProfileQuotesUiState {
    val print = cards[cardKey(tile, pinned = false)] ?: return copy(pinned = tile)

    return copy(pinned = tile, cards = cards + (cardKey(tile, pinned = true) to print))
}

/** No card is pinned any more: the one that was goes back to its place in the grid, [home], with its print. */
internal fun ProfileQuotesUiState.unpinned(home: QuoteTile?): ProfileQuotesUiState {
    val print = pinned?.let { cards[cardKey(it, pinned = true)] }

    if (home == null || print == null) return copy(pinned = null)

    return copy(pinned = null, cards = cards + (cardKey(home, pinned = false) to print))
}

/**
 * The words of [open] show without another tap, even when their author edited them since the member [asked]. The pinned
 * card, which no page of the grid holds, becomes [open] unless it changed in between.
 */
internal fun ProfileQuotesUiState.revealed(asked: QuoteTile, open: QuoteTile): ProfileQuotesUiState {
    val card = if (pinned == asked) open else pinned?.withRevealedContent(open)

    return copy(pinned = card, unveiled = unveiled + open.revealKey)
}

/** A saved quote and its published tile leave the grid together during the undo window. */
private val QuoteTile.removalId: Long get() = quoteId ?: postId ?: id

sealed interface ProfileQuotesAction {
    data class Load(val first: Boolean) : ProfileQuotesAction

    /** The member came back to the tab, which reads again the cards it shows. */
    data object Returned : ProfileQuotesAction
    data class SelectSegment(val segment: QuoteSegment) : ProfileQuotesAction
    data class Print(val tile: QuoteTile, val width: Int, val pinned: Boolean = false) : ProfileQuotesAction
    data class Forget(val tile: QuoteTile, val pinned: Boolean = false) : ProfileQuotesAction
    data class Open(val tile: QuoteTile) : ProfileQuotesAction
    data class Toggle(val tile: QuoteTile) : ProfileQuotesAction
    data object ClearSelection : ProfileQuotesAction
    data object Withdraw : ProfileQuotesAction
    data object Delete : ProfileQuotesAction
    data class Resolve(val noticeId: String, val undo: Boolean) : ProfileQuotesAction
    data class Reveal(val tile: QuoteTile) : ProfileQuotesAction
    data object MessageShown : ProfileQuotesAction

    /** An action of a quote's lifted menu; [pinned] says it was picked on the pinned card. */
    data class Command(val tile: QuoteTile, val command: QuoteCommand, val pinned: Boolean) : ProfileQuotesAction

    /** The profile pins another post, or none, from elsewhere. */
    data class PinnedChanged(val postId: Long?) : ProfileQuotesAction
    data object ShareStarted : ProfileQuotesAction
}

/** The prints of [keys] are dropped, to print their tiles again. */
internal fun ProfileQuotesUiState.reprinting(keys: Set<String>): ProfileQuotesUiState =
    copy(cards = cards - keys, unprinted = unprinted - keys)

/**
 * The key of a tile's print, which changes with the card the server keeps for it: a card edited elsewhere prints
 * again rather than keep its old picture.
 */
internal fun cardKey(tile: QuoteTile, pinned: Boolean): String {
    val print = "${tile.key}@${tile.design.hashCode()}"

    return if (pinned) "pinned/$print" else print
}
