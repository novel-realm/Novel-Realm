package com.novelrealm.mobile.core.data.comments.discussion

import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.dataOrNull
import com.novelrealm.mobile.core.network.isGone
import com.novelrealm.mobile.core.ui.comment.discussion.CommentOrder
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionUiState
import com.novelrealm.mobile.core.ui.discussion.heldArrivals
import com.novelrealm.mobile.core.ui.error.toUiText
import kotlinx.coroutines.launch

private const val PAGE_SIZE = 6

internal class DiscussionPages(private val source: DiscussionSource<*>, private val host: DiscussionHost) {
    private val update = host.update
    private val current = host.current
    private var nextPage = 0
    private var revision = 0L
    private var focus: Long? = null
    private var revealed: Long? = null

    fun reset(highlight: Long? = null) {
        revision++
        nextPage = 0
        focus = null
        revealed = null
        update {
            it.copy(threads = emptyList(), firstPage = 0, total = 0, isLoading = false, isLoadingMore = false,
                endReached = false, error = null, actionError = null, highlightedCommentId = highlight,
                missingCommentId = null, arrivals = emptySet(), replyCounts = emptyMap(), reactorsId = null)
        }
    }

    fun load() {
        val request = ++revision
        val order = current().order
        nextPage = 0
        update {
            it.copy(firstPage = 0, isLoading = true, isLoadingMore = false, error = null,
                actionError = null, endReached = false)
        }

        host.scope.launch {
            if (revision != request) return@launch

            val result = source.page(order, 0, PAGE_SIZE)

            if (revision != request) return@launch

            when (result) {
                is ApiResult.Success -> {
                    nextPage = 1
                    update { it.loaded(result.data) }
                    seek()
                    showTotal(request, result.data)
                }
                is ApiResult.Error -> update { it.copy(isLoading = false, error = result.toUiText()) }
            }
        }
    }

    fun loadMore(previous: Boolean = false) {
        val state = current()
        val page = if (previous) state.firstPage - 1 else nextPage

        if (!state.canExtend(previous)) return

        val request = ++revision
        update { it.copy(isLoadingMore = true, actionError = null) }
        host.scope.launch {
            if (revision != request) return@launch

            val result = source.page(state.order, page, PAGE_SIZE)

            if (revision != request) return@launch

            when (result) {
                is ApiResult.Success -> {
                    nextPage = maxOf(nextPage, page + 1)
                    update { it.extended(result.data, page, previous) }
                    seek()
                }
                is ApiResult.Error -> update { it.copy(isLoadingMore = false, actionError = result.toUiText()) }
            }
        }
    }

    fun reveal(id: Long) {
        if (revealed == id && source.locate == null) return

        revealed = id
        focus = id
        update { it.copy(missingCommentId = null) }
        seek()
    }

    private fun seek() {
        val id = focus ?: return
        val state = current()

        if (state.reading || state.isSending || state.error != null) return

        focus = null

        when {
            state.holds(id) -> update { it.focusing(id) }
            source.locate != null -> locate(id, state.order)
            state.threads.any { it.id == id } -> Unit
            state.endReached -> update { it.copy(missingCommentId = id) }
            else -> {
                focus = id
                loadMore()
            }
        }
    }

    private fun locate(id: Long, order: CommentOrder) {
        val lookup = source.locate ?: return
        val request = ++revision

        update { it.copy(isLoadingMore = true, actionError = null) }
        host.scope.launch {
            val result = lookup(id, order, PAGE_SIZE)

            if (revision == request) located(id, result)
        }
    }

    private fun located(id: Long, result: ApiResult<LocatedPage?>) {
        val match = result.dataOrNull()
        val failure = (result as? ApiResult.Error)?.takeUnless { it.isGone }

        if (match != null) nextPage = match.index + 1

        update {
            val ready = it.copy(isLoadingMore = false)

            when {
                failure != null -> ready.copy(actionError = failure.toUiText())
                match == null -> ready.focusing(id)
                else -> ready.loaded(match.page).copy(firstPage = match.index, arrivals = emptySet()).focusing(id)
            }
        }

        if (failure != null && focus == null) focus = id else seek()
    }

    fun invalidate() {
        revision++
        update { it.copy(isLoading = false, isLoadingMore = false) }
    }

    fun refresh() {
        val state = current()
        val shown = nextPage - state.firstPage

        if (state.isLoading || state.error != null || shown == 0) return load()

        if (state.isLoadingMore) return

        val request = ++revision
        host.scope.launch {
            val pages = readShown(request, shown, state) ?: return@launch

            // A deletion, vote or reaction changed the rows while the server was sending the old page.
            if (current().threads !== state.threads) return@launch refresh()

            val known = state.threads.mapTo(mutableSetOf()) { it.id }
            val pushed = pages.drop(shown).flatMap { it.content }.filter { it.id in known }
            val fresh = (pages.take(shown).flatMap { it.content } + pushed).distinctBy { it.id }
            update {
                it.loaded(DiscussionPage(fresh, pages[shown - 1].last, pages.first().total))
                    .copy(arrivals = heldArrivals(it.threads, fresh, it.arrivals))
            }

            if (state.firstPage == 0) showTotal(request, pages.first())
            seek()
        }
    }

    /** Ask the server again even for displaced roots, as a member may have blocked their author since. */
    private suspend fun readShown(request: Long, shown: Int, state: DiscussionUiState): List<DiscussionPage>? {
        val pages = mutableListOf<DiscussionPage>()

        do {
            if (revision != request) break

            pages += source.page(state.order, state.firstPage + pages.size, PAGE_SIZE).dataOrNull() ?: return null
        } while (pages.size < shown || pages.last().stopsBefore(state))

        // A later page or a local send advances the revision while these requests are in flight.
        return pages.takeIf { revision == request }
    }

    private suspend fun showTotal(request: Long, page: DiscussionPage) {
        if (page.total != null) return

        val total = source.count() ?: return

        if (revision == request) update { it.copy(total = total) }
    }
}
