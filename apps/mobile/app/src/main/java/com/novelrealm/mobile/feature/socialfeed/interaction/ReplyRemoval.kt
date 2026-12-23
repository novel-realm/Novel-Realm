package com.novelrealm.mobile.feature.socialfeed.interaction

import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.client.model.SocialReplyResponse
import com.novelrealm.mobile.core.data.publication.PostChange

/** A reported reply or one pending deletion leaves the list and the count at once. */
internal fun PostUiState.removing(reply: SocialReplyResponse): PostUiState =
    copy(replies = replies.filterNot { it.id == reply.id }, post = post?.oneReplyLess())

/** The reply comes back where it stood, and into the count. */
internal fun PostUiState.restoring(removed: IndexedValue<SocialReplyResponse>): PostUiState {
    val others = replies.filterNot { it.id == removed.value.id }

    return copy(replies = others.take(removed.index) + removed.value + others.drop(removed.index),
        post = post?.let { it.copy(replyCount = it.replyCount + 1) })
}

/** The server still counts replies hidden on this page until their undo notices expire. */
internal fun PostUiState.excludingPendingReplies(row: SocialPostResponse): SocialPostResponse =
    if (removingReplies.isEmpty()) row
    else row.copy(replyCount = (row.replyCount - removingReplies.size).coerceAtLeast(0))

/** Other pending removals can still be undone, so they count until each is confirmed. */
internal fun PostUiState.replyChange(removedReplyId: Long? = null): PostChange? {
    val current = post ?: return null
    val remaining = current.replyCount + removingReplies.count { it.key.value.id != removedReplyId }

    return if (current.deleted && remaining == 0L) PostChange.Withdrawn(current.id)
        else PostChange.Replied(current.id, remaining)
}

private fun SocialPostResponse.oneReplyLess() = copy(replyCount = (replyCount - 1).coerceAtLeast(0))
