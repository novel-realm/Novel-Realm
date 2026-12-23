package com.novelrealm.mobile.feature.reader.comment.paging

import com.novelrealm.client.model.ChapterCommentResponse
import com.novelrealm.client.model.PageResponseChapterCommentResponse
import com.novelrealm.client.model.SourceKind
import com.novelrealm.mobile.core.data.discussion.CommentRepository
import com.novelrealm.mobile.core.data.discussion.DiscussionUpdatesRepository
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.dataOrNull
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.core.ui.comment.thread.toThreadComment
import com.novelrealm.mobile.core.ui.discussion.heldArrivals
import com.novelrealm.mobile.feature.reader.comment.discussion.ChapterCommentsUiState
import com.novelrealm.mobile.feature.reader.comment.discussion.withNextPage
import com.novelrealm.mobile.feature.reader.live.followDiscussion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** How many threads the chapter shows at first, and at each "see more". */
internal const val COMMENT_PAGE_SIZE = 6

internal class ChapterCommentPages(private val chapterId: Long, private val commentRepository: CommentRepository,
    private val scope: CoroutineScope,
    private val update: ((ChapterCommentsUiState) -> ChapterCommentsUiState) -> Unit) {
    private var nextPage = 0
    private var revision = 0L
    private var refreshAfterSend = false

    fun start(updates: DiscussionUpdatesRepository, watchers: StateFlow<Int>, current: () -> ChapterCommentsUiState) {
        if (chapterId <= 0) {
            update { it.copy(isLoading = false) }

            return
        }

        load()
        scope.followDiscussion(updates.changes(chapterId), SourceKind.CHAPTER_COMMENT, watchers) {
            refreshShown(current())
        }
    }

    fun beginSend() {
        revision++
    }

    fun finishSend(current: ChapterCommentsUiState) {
        if (refreshAfterSend) {
            refreshAfterSend = false
            refreshShown(current)
        }
    }

    /**
     * The first page carries the total of the chapter; a server that sends none is asked for it apart, once the page
     * arrived.
     */
    fun load() {
        update { it.copy(isLoading = true, error = null, endReached = false) }
        nextPage = 0

        val request = revision

        scope.launch {
            when (val result = commentRepository.getComments(chapterId, page = 0, size = COMMENT_PAGE_SIZE)) {
                is ApiResult.Success -> {
                    nextPage = 1
                    update {
                        it.copy(isLoading = false, threads = result.data.content, endReached = result.data.isLastPage)
                    }

                    showTotal(request, result.data.total?.let { ApiResult.Success(it) }
                        ?: commentRepository.getCount(chapterId))
                }

                is ApiResult.Error -> update { it.copy(isLoading = false, error = result.toUiText()) }
            }
        }
    }

    fun loadMore(current: ChapterCommentsUiState) {
        val busy = current.isLoading || current.isLoadingMore || current.isSending

        if (current.endReached || busy) return

        update { it.copy(isLoadingMore = true, actionError = null) }
        scope.launch {
            when (val result = commentRepository.getComments(chapterId, page = nextPage, size = COMMENT_PAGE_SIZE)) {
                is ApiResult.Success -> {
                    nextPage += 1
                    update {
                        it.copy(
                            isLoadingMore = false,
                            threads = it.threads.withNextPage(result.data.content),
                            endReached = result.data.isLastPage,
                        )
                    }
                }

                is ApiResult.Error -> update {
                    it.copy(isLoadingMore = false, actionError = result.toUiText())
                }
            }
        }
    }

    /**
     * Refetches the pages already shown, in place and without a spinner: a comment another reader posts then appears
     * without sending this one back to the first page.
     */
    private fun refreshShown(current: ChapterCommentsUiState) {
        val shownPages = nextPage

        if (current.isSending) {
            refreshAfterSend = true

            return
        }

        if (shownPages == 0 || current.isLoading || current.isLoadingMore) return

        val request = ++revision

        scope.launch {
            val pages = readShown(shownPages, current.threads) ?: return@launch

            // A "see more" that ended meanwhile added a page these do not hold: the next change refetches it too.
            if (nextPage != shownPages || revision != request) return@launch

            mergePages(pages, shownPages, current)

            val total = pages.first().total

            if (total == null) refreshTotal() else showTotal(request, ApiResult.Success(total))
        }
    }

    /**
     * The first [shownPages] pages, then the ones where new roots pushed the end of [threads]. The server judges these
     * again rather than the screen keeping them: a member blocked since may have written there. Null when a page fails.
     */
    private suspend fun readShown(shownPages: Int,
        threads: List<ChapterCommentResponse>): List<PageResponseChapterCommentResponse>? {
        val pages = mutableListOf<PageResponseChapterCommentResponse>()

        do {
            pages += commentRepository.getComments(chapterId, pages.size, COMMENT_PAGE_SIZE).dataOrNull() ?: return null
        } while (pages.size < shownPages || pages.last().stopsBefore(threads.lastOrNull()))

        return pages
    }

    /** Of the pages past the [shownPages] first, only the roots already on screen stay: the others wait for a tap. */
    private fun mergePages(pages: List<PageResponseChapterCommentResponse>, shownPages: Int,
        previous: ChapterCommentsUiState) {
        val end = pages[shownPages - 1].isLastPage
        val known = previous.threads.mapTo(mutableSetOf()) { it.id }
        val pushed = pages.drop(shownPages).flatMap { it.content }.filter { it.id in known }
        val fresh = (pages.take(shownPages).flatMap { it.content } + pushed).distinctBy { it.id }

        update {
            it.copy(
                threads = fresh,
                arrivals = heldArrivals(it.threads.map { row -> row.toThreadComment() },
                    fresh.map { row -> row.toThreadComment() }, it.arrivals),
                endReached = end,
            )
        }
    }

    /** The total counts the replies too, which the loaded threads do not tell. */
    private fun refreshTotal() {
        val request = revision
        scope.launch { showTotal(request, commentRepository.getCount(chapterId)) }
    }

    /** A total asked before a comment was sent is left out: the send changed it. */
    private fun showTotal(request: Long, result: ApiResult<Long>) {
        if (result is ApiResult.Success && revision == request) update { it.copy(total = result.data) }
    }
}

private val PageResponseChapterCommentResponse.isLastPage: Boolean get() = page >= totalPages - 1

/** Whether [oldest], the last root on screen, lies on a later page: the roots come from the newest to the oldest. */
private fun PageResponseChapterCommentResponse.stopsBefore(oldest: ChapterCommentResponse?): Boolean {
    val boundary = content.lastOrNull()

    if (isLastPage || boundary == null || oldest == null) return false

    return compareValuesBy(oldest, boundary, { it.createdAt }, { it.id }) < 0
}
