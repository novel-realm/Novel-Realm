package com.novelrealm.mobile.core.ui.comment.discussion

import com.novelrealm.client.model.CommentReactionsResponse
import com.novelrealm.client.model.CommentVotesResponse
import com.novelrealm.mobile.core.ui.comment.thread.ThreadComment
import com.novelrealm.mobile.core.ui.comment.thread.deletedRoot
import com.novelrealm.mobile.core.ui.comment.thread.withReactions
import com.novelrealm.mobile.core.ui.comment.thread.withVotes

internal fun List<ThreadComment>.withNextPage(
    page: List<ThreadComment>,
): List<ThreadComment> =
    (this + page).distinctBy { it.id }

internal fun List<ThreadComment>.withCreated(
    created: ThreadComment,
    rootId: Long?,
    order: CommentOrder,
): List<ThreadComment> {
    val added = when {
        rootId != null -> map { thread ->
            if (thread.id == rootId) thread.copy(replies = thread.replies + created) else thread
        }

        order == CommentOrder.Newest -> listOf(created) + this
        else -> this + created
    }

    return added.ranked(order)
}

internal fun List<ThreadComment>.ranked(order: CommentOrder): List<ThreadComment> =
    if (order == CommentOrder.Discussed) sortedWith(
        compareByDescending<ThreadComment> { it.replies.size }
            .thenByDescending { it.createdAt }
            .thenByDescending { it.id },
    ) else this

internal fun List<ThreadComment>.withReplaced(
    updated: ThreadComment,
    rootId: Long?,
): List<ThreadComment> = map { thread ->
    when (thread.id) {
        updated.id -> if (thread.deleted) thread else updated.copy(replies = thread.replies)
        rootId -> thread.copy(replies = thread.replies.map { if (it.id == updated.id) updated else it })
        else -> thread
    }
}

internal fun List<ThreadComment>.withoutComment(
    commentId: Long,
): List<ThreadComment> = mapNotNull { root ->
    when {
        root.id == commentId -> root.tombstone()
        root.replies.any { it.id == commentId } -> {
            val replies = root.replies.filterNot { it.id == commentId }
            root.copy(replies = replies).takeUnless { root.deleted && replies.isEmpty() }
        }
        else -> root
    }
}

private fun ThreadComment.tombstone(): ThreadComment? = if (replies.isEmpty()) null else
    deletedRoot(id, createdAt, replies, spoiler)

internal fun List<ThreadComment>.withReactions(updated: CommentReactionsResponse): List<ThreadComment> =
    map { it.withReactions(updated) }

internal fun List<ThreadComment>.withVotes(updated: CommentVotesResponse): List<ThreadComment> =
    map { it.withVotes(updated) }

internal fun List<ThreadComment>.message(id: Long): ThreadComment? = firstNotNullOfOrNull { root ->
    if (root.id == id) root else root.replies.firstOrNull { it.id == id }
}
