package com.novelrealm.mobile.feature.socialfeed.interaction

import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.data.publication.samePublication
import com.novelrealm.mobile.core.data.publication.PostChange
import com.novelrealm.mobile.core.data.publication.withoutPublication
import com.novelrealm.mobile.core.data.publication.withRevealedContent
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.postcaption.postVeil
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionUiState
import com.novelrealm.mobile.core.ui.noticequeue.PendingCommit

data class PostUiState(
    val busy: Boolean = false,
    val refreshing: Boolean = false,
    val post: SocialPostResponse? = null,
    val revealed: Boolean = false,
    val unveiled: Boolean = false,
    val discussion: DiscussionUiState = DiscussionUiState(),
    val removed: PostModeration? = null,
    val failed: PostAction? = null,
    val error: UiText? = null,
    val notice: UiText? = null,
    val deleting: List<PendingCommit<Long>> = emptyList(),
) {
    internal val canPoll get() = error == null && !discussion.isSending
    val veil get() = post?.postVeil(revealed || unveiled)
    val open get() = post != null && removed == null && veil == null
}

internal fun PostUiState.hearted(reacted: Boolean, count: Long): PostUiState =
    copy(post = post?.copy(reacted = reacted, reactionCount = count), notice = null)

internal fun PostUiState.withPendingRemovals(): PostUiState {
    val shown = if (post != null && (discussion.isLoading || discussion.error != null)) {
        discussion.copy(total = post.replyCount)
    } else discussion.withPendingRemovals()

    val article = if (deleting.isEmpty()) post else post?.withoutPublication()

    return copy(discussion = shown, post = if (shown.total == discussion.total) article
        else article?.copy(replyCount = shown.total))
}

internal fun PostUiState.afterRemoval(change: PostChange.Removal): PostUiState {
    val previous = post?.takeIf(change::matches) ?: return this
    val remaining = change.remaining(previous)

    return copy(post = remaining, removed = PostModeration.Delete.takeIf { remaining == null })
}

internal fun PostUiState.updated(row: SocialPostResponse, reveal: Boolean): PostUiState {
    val same = post != null && post.samePublication(row)
    val keep = same && revealed && !row.deleted && !row.attachmentDeleted
    val article = if (keep) row.withRevealedContent(post) else row

    return copy(post = article, revealed = reveal || keep, unveiled = same && unveiled)
}
