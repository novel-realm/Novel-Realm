package com.novelrealm.mobile.feature.socialfeed.interaction

import com.novelrealm.client.model.PostContentResponse
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.client.model.SocialReplyResponse
import com.novelrealm.client.model.UserResponse
import com.novelrealm.mobile.core.data.publication.PostChange
import com.novelrealm.mobile.core.data.publication.withoutPublication
import com.novelrealm.mobile.core.ui.noticequeue.PendingCommit
import com.novelrealm.mobile.core.designsystem.text.UiText

/**
 * A post's page: the post, its replies and the reply just sent, what the member did to it, [me] for the avatar of the
 * reply bar, [notice], a failure that undid what the member saw happen at once, such as a heart, [deleting], the
 * deletion waiting for its « Annuler », and [removingReplies], the replies whose removal waits for theirs, each with
 * the place it held in the list.
 */
data class PostUiState(
    val busy: Boolean = false,
    val sendingReply: Boolean = false,
    val post: SocialPostResponse? = null,
    val revealed: Boolean = false,
    val revealedContent: PostContentResponse? = null,
    val replies: List<SocialReplyResponse> = emptyList(),
    val nextCursor: String? = null,
    val repliesLoaded: Boolean = false,
    val sent: Long? = null,
    val removed: PostModeration? = null,
    val failed: PostAction? = null,
    val error: UiText? = null,
    val me: UserResponse? = null,
    val notice: UiText? = null,
    val deleting: List<PendingCommit<Long>> = emptyList(),
    val removingReplies: List<PendingCommit<IndexedValue<SocialReplyResponse>>> = emptyList(),
)

internal fun PostUiState.display(row: SocialPostResponse): SocialPostResponse {
    val content = revealedContent?.takeIf { row.spoilerHidden && !row.deleted && !row.attachmentDeleted }
        ?: return row

    return row.copy(content = content, spoilerHidden = false)
}

internal fun PostUiState.pendingWithdrawal(): PostUiState =
    if (deleting.isEmpty()) this else copy(post = post?.withoutPublication(), revealedContent = null)

/** Returning from a profile must never redisplay its blocked author, even from a response already in flight. */
internal fun PostUiState.afterBlock(authors: Set<Long>): PostUiState {
    val current = post ?: return this

    return when {
        authors.isEmpty() -> this
        current.author.id in authors -> PostUiState(removed = PostModeration.Block)
        else -> {
            val kept = replies.filterNot { it.author.id in authors }
            val dropped = replies.size - kept.size

            copy(replies = kept, post = current.copy(replyCount = (current.replyCount - dropped).coerceAtLeast(0)))
        }
    }
}

/** The server still counts replies hidden on this page until their undo notices expire. */
internal fun PostUiState.excludingPendingReplies(row: SocialPostResponse): SocialPostResponse =
    if (removingReplies.isEmpty()) row
    else row.copy(replyCount = (row.replyCount - removingReplies.size).coerceAtLeast(0))

internal fun PostUiState.afterRemoval(change: PostChange.Removal): PostUiState {
    val previous = post?.takeIf(change::matches) ?: return this

    // If the read failed, the fallback must also keep a thread whose last reply can still be restored.
    val confirmed = previous.copy(replyCount = previous.replyCount + removingReplies.size)
    val remaining = change.remaining(confirmed)?.let { excludingPendingReplies(it) }

    return copy(post = remaining, removed = PostModeration.Delete.takeIf { remaining == null },
        revealedContent = null, revealed = revealed && remaining?.spoilerHidden == false)
}

/** Other pending removals can still be undone, so they count until each is confirmed. */
internal fun PostUiState.replyChange(removedReplyId: Long? = null): PostChange? {
    val current = post ?: return null
    val remaining = current.replyCount + removingReplies.count { it.key.value.id != removedReplyId }

    return if (current.deleted && remaining == 0L) PostChange.Withdrawn(current.id)
        else PostChange.Replied(current.id, remaining)
}

/** A reported reply or one pending deletion leaves the list and the count at once. */
internal fun PostUiState.removing(reply: SocialReplyResponse): PostUiState =
    copy(replies = replies.filterNot { it.id == reply.id }, post = post?.oneReplyLess())

/** The reply comes back where it stood, and into the count. */
internal fun PostUiState.restoring(removed: IndexedValue<SocialReplyResponse>): PostUiState {
    val others = replies.filterNot { it.id == removed.value.id }

    return copy(replies = others.take(removed.index) + removed.value + others.drop(removed.index),
        post = post?.let { it.copy(replyCount = it.replyCount + 1) })
}

private fun SocialPostResponse.oneReplyLess() = copy(replyCount = (replyCount - 1).coerceAtLeast(0))
