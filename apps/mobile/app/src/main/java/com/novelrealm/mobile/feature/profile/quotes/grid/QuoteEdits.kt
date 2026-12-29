package com.novelrealm.mobile.feature.profile.quotes.grid

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.data.passage.QuoteRepository
import com.novelrealm.mobile.core.data.profile.ProfileContentRepository
import com.novelrealm.mobile.core.data.publication.PostChange
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.isGone
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.core.ui.noticequeue.DeferredCommits
import com.novelrealm.mobile.feature.profile.quotes.panel.QuoteSegment
import com.novelrealm.mobile.feature.profile.quotes.panel.QuoteTile
import com.novelrealm.mobile.feature.profile.quotes.panel.pinning
import com.novelrealm.mobile.feature.profile.quotes.panel.unpinned
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.launch

/**
 * What the owner changes from the grid: the pin, the publications, the deletions. Each shows at once, the pinned card
 * moving first or back in its place and the counts of the profile following, so that nothing loads again. A deletion
 * waits for its Undo action, and is sent when [scope] ends if it still waits. In a [preview], the pinned card is read
 * as members see it.
 */
internal class QuoteEdits(
    private val scope: CoroutineScope,
    private val content: ProfileContentRepository,
    private val quotes: QuoteRepository,
    private val grid: QuoteGrid,
    private val preview: Boolean = false,
) {
    private val state = grid.state
    var pinnedPost: Long? = null
        private set
    private val removals = DeferredCommits<QuoteTile>(scope) { pending ->
        grid.change { it.copy(removals = pending) }
    }

    /** Follows the pin the profile reports, which may come from the Fil or from the page of the pinned quote. */
    fun pinned(postId: Long?, refresh: Boolean = false) {
        if (postId == pinnedPost && !refresh) return

        pinnedPost = postId

        if (postId == null || grid.published.isHidden(postId)) {
            grid.change { it.copy(pinned = null) }

            return
        }

        scope.launch {
            val post = (content.post(postId, preview) as? ApiResult.Success)?.data ?: return@launch

            if (pinnedPost != postId || grid.published.isHidden(postId) ||
                post.content?.quoteId?.let(grid.saved::isHidden) == true) return@launch

            if (!post.deleted && !post.attachmentDeleted) {
                grid.change { it.copy(pinned = QuoteTile.of(post)) }
            }
        }
    }

    fun pin(tile: QuoteTile) {
        val postId = tile.postId ?: return
        val before = state.value.pinned

        pinnedPost = postId
        grid.change { it.pinning(tile) }
        scope.launch { confirmPin(content.pin(postId), before) }
    }

    fun unpin() {
        val before = state.value.pinned ?: return
        val list = if (state.value.segment == QuoteSegment.All) grid.saved else grid.published
        val home = list.page.value.items.firstOrNull { it.postId == before.postId }

        pinnedPost = null
        grid.change { it.unpinned(home) }
        scope.launch { confirmPin(content.unpin(), before) }
    }

    private fun confirmPin(result: ApiResult<*>, before: QuoteTile?) {
        if (result is ApiResult.Success) return grid.edited()

        pinnedPost = before?.postId
        grid.change { it.copy(pinned = before, message = UiText.Resource(R.string.profile_quote_pin_failed)) }
    }

    fun withdraw(tiles: List<QuoteTile>) {
        grid.change { it.copy(selection = emptySet()) }
        tiles.forEach { tile ->
            val post = tile.postId ?: return@forEach

            removals.stage(tile, UiText.Resource(R.string.profile_quote_withdrawn_message)) {
                val result = content.withdraw(post)

                if (result is ApiResult.Error) grid.change { it.copy(message = result.toUiText()) }
            }
        }
    }

    private fun withdrawn(post: Long) {
        if (pinnedPost != post && grid.saved.page.value.items.none { it.postId == post } &&
            grid.published.page.value.items.none { it.postId == post }) return

        if (pinnedPost == post) pinnedPost = null

        grid.saved.change { items -> items.map { if (it.postId == post) it.copy(postId = null) else it } }
        grid.published.change { items -> items.filterNot { it.postId == post } }
        grid.change { if (it.pinned?.postId == post) it.copy(pinned = null) else it }
        grid.edited()
    }

    fun remove(tiles: List<QuoteTile>) {
        grid.change { it.copy(selection = emptySet()) }
        tiles.forEach { tile ->
            removals.stage(tile, UiText.Resource(R.string.profile_quote_removed_message)) { delete(tile) }
        }
    }

    /** The undo of a deletion ran out, or was used. */
    fun resolve(noticeId: String, undo: Boolean) {
        removals.resolve(noticeId, undo)
    }

    private suspend fun delete(tile: QuoteTile) {
        val quote = tile.quoteId ?: return

        val result = quotes.delete(quote)

        if (result is ApiResult.Error && !result.isGone) grid.change { it.copy(message = result.toUiText()) }
    }

    private fun deleted(quote: Long) {
        if (state.value.pinned?.quoteId == quote) pinnedPost = null

        grid.saved.visibility(quote, hide = true)
        grid.published.change { items -> items.filterNot { it.quoteId == quote } }
        grid.change { if (it.pinned?.quoteId == quote) it.copy(pinned = null) else it }
        grid.edited()
    }

    /**
     * A quote published through the composer gets its globe, and its card first among the published ones. A quote
     * kept from a chapter, or whose card was saved, reads the saved quotes again, and [reprint] prints its tiles anew:
     * the grid stays composed behind La Forge.
     */
    fun follow(reprint: (Long) -> Unit) {
        scope.launch {
            content.changes.filterIsInstance<PostChange.Withdrawn>().collect { withdrawn(it.id) }
        }

        scope.launch {
            quotes.changed.collect { change ->
                if (change.deleted) deleted(change.id) else reprint(change.id)

                // Numbered pages shift after a deletion.
                grid.saved.refresh()
            }
        }

        scope.launch {
            content.changes.filterIsInstance<PostChange.Published>().collect { grid.markPublished(it.post) }
        }
    }
}
