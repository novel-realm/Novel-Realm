package com.novelrealm.mobile.core.data.comments.discussion

import com.novelrealm.client.model.CreateChapterCommentRequest
import com.novelrealm.client.model.PageResponseChapterCommentResponse
import com.novelrealm.client.model.UpdateChapterCommentRequest
import com.novelrealm.mobile.core.ui.comment.discussion.CommentOrder
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionUiState
import com.novelrealm.mobile.core.ui.comment.discussion.highlighting
import com.novelrealm.mobile.core.ui.comment.discussion.resolvingReply
import com.novelrealm.mobile.core.ui.comment.discussion.withNextPage
import com.novelrealm.mobile.core.ui.comment.thread.containsComment
import com.novelrealm.mobile.core.ui.comment.thread.toThreadComment
import com.novelrealm.mobile.core.ui.discussion.reusing

internal interface PagedCommentSource : DiscussionSource<CreateChapterCommentRequest> {
    override val requestSerializer get() = CreateChapterCommentRequest.serializer()
    override val orders get() = listOf(CommentOrder.Newest, CommentOrder.Discussed)

    override fun request(message: CommentMessage, parentId: Long?): CreateChapterCommentRequest {
        val gif = message.gif

        // An unmarked retry must still match the receipt written before the spoiler field existed.
        return CreateChapterCommentRequest(
            body = message.body, parentId = parentId, mentionedUserIds = message.mentionedUserIds,
            gifUrl = gif?.url, gifPreviewUrl = gif?.previewUrl, gifId = gif?.id?.takeIf { it.isNotBlank() },
            gifWidth = gif?.width, gifHeight = gif?.height, spoiler = message.spoiler.takeIf { it },
        )
    }
}

internal val CommentOrder.sort: String get() = if (this == CommentOrder.Discussed) "discussed" else "recent"

internal fun PageResponseChapterCommentResponse.toDiscussionPage() =
    DiscussionPage(content.map { it.toThreadComment() }, page >= totalPages - 1, total)

internal fun CommentMessage.updateRequest() = UpdateChapterCommentRequest(body, mentionedUserIds, spoiler)

internal fun DiscussionUiState.loaded(page: DiscussionPage): DiscussionUiState {
    val fresh = page.content.reusing(threads)

    return copy(threads = fresh, total = page.total ?: total, isLoading = false, error = null,
        endReached = page.last).resolvingReply()
}

internal fun DiscussionPage.stopsBefore(state: DiscussionUiState): Boolean {
    val boundary = content.lastOrNull()
    val oldest = state.threads.lastOrNull()

    if (last || boundary == null || oldest == null) return false

    return state.order == CommentOrder.Newest &&
        compareValuesBy(oldest, boundary, { it.createdAt }, { it.id }) < 0
}

internal fun DiscussionUiState.canExtend(previous: Boolean): Boolean =
    !reading && !isSending && (if (previous) firstPage > 0 else !endReached)

internal fun DiscussionUiState.extended(page: DiscussionPage, index: Int, previous: Boolean): DiscussionUiState {
    val result = if (previous) {
        copy(firstPage = index, total = page.total ?: total, threads = page.content.withNextPage(threads))
    } else {
        copy(endReached = page.last, threads = threads.withNextPage(page.content))
    }

    return result.copy(isLoadingMore = false).resolvingReply()
}

internal fun DiscussionUiState.focusing(id: Long): DiscussionUiState {
    val root = threads.firstOrNull { it.containsComment(id) }
        ?: return copy(missingCommentId = id, highlightedCommentId = null)

    return copy(missingCommentId = null, arrivals = arrivals - id - root.id).highlighting(id)
}
