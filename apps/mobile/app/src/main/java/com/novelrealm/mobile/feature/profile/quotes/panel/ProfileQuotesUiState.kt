package com.novelrealm.mobile.feature.profile.quotes.panel

import com.novelrealm.client.model.QuoteResponse
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.data.card.prints.image.live
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.data.passage.CardSource
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.veil.NrVeilReason
import com.novelrealm.mobile.core.designsystem.veil.NrVeilUiState
import com.novelrealm.mobile.core.data.card.shown.CardAuthor
import com.novelrealm.mobile.core.data.card.shown.CardOrigin
import com.novelrealm.mobile.core.data.card.shown.ShownCard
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
 * revealed. [author] is null for the owner of the grid, who sees each card as it is now.
 */
data class QuoteTile(
    val id: Long,
    val passage: CardPassage,
    val quoteId: Long?,
    val postId: Long?,
    val saved: Boolean,
    val spoilerHidden: Boolean = false,
    val spoiler: Boolean = false,
    val print: CardPrint? = null,
    val takenDown: Boolean = false,
    val postUpdatedAt: String? = null,
    val author: CardAuthor? = null,
    val date: String? = null,
) {
    val key: String get() = if (saved) "quote/$id" else "post/$id"
    internal val revealKey = "$key/$spoiler/$postUpdatedAt"

    internal fun withRevealedContent(open: QuoteTile): QuoteTile =
        if (spoilerHidden && revealKey == open.revealKey) open else this

    val source: CardSource get() = CardSource(passage, quoteId, postId, print = print)

    /** The card opened in full: a quote of the owner's own, else the publication a visitor sees. */
    fun shown(): ShownCard? {
        val origin = if (author == null && quoteId != null) CardOrigin.Quote(quoteId)
            else CardOrigin.Post(postId ?: return null)

        return ShownCard(source, origin, author, date)
    }

    /** With the card this phone holds of the quote, when it is newer. */
    internal fun live(held: Map<Long, CardPrint>): QuoteTile =
        if (quoteId == null || quoteId !in held) this else copy(print = held[quoteId].live(print))

    fun facts(pinned: Boolean) =
        QuoteFacts(published = postId != null, pinned = pinned, quote = quoteId != null, spoiler = spoiler)

    companion object {
        fun of(quote: QuoteResponse): QuoteTile {
            val source = CardSource.of(quote)

            return QuoteTile(quote.id, source.passage, source.quoteId, source.postId, saved = true,
                spoiler = quote.spoiler, print = source.print, date = quote.createdAt)
        }

        fun of(post: SocialPostResponse): QuoteTile {
            val source = CardSource.tile(post)

            return QuoteTile(post.id, source.passage, source.quoteId, source.postId, false, post.spoilerHidden,
                post.spoiler, source.print, takenDown = post.mine && post.takenDown && !post.deleted,
                postUpdatedAt = post.updatedAt, author = CardAuthor.of(post), date = post.publishedAt)
        }
    }
}

/**
 * The grid of a profile's quotes. [selection] holds the keys of the tiles picked, the pinned one included, in either
 * segment.
 */
data class ProfileQuotesUiState(
    val owner: Boolean = false,
    val segment: QuoteSegment = QuoteSegment.Published,
    val page: ProfilePage<QuoteTile> = ProfilePage(),
    val pinned: QuoteTile? = null,
    val selection: Set<String> = emptySet(),
    val removals: List<PendingCommit<QuoteTile>> = emptyList(),
    /** The keys of the tiles marked as spoilers that the visitor revealed. */
    val unveiled: Set<String> = emptySet(),
    val message: UiText? = null,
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
}

/** The key of a tile in the grid, where the pinned card has a place of its own. */
internal fun cardKey(tile: QuoteTile, pinned: Boolean): String = if (pinned) "pinned/${tile.key}" else tile.key
