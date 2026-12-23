package com.novelrealm.mobile.feature.socialfeed.interaction

import com.novelrealm.client.model.CursorPageResponseSocialReplyResponse
import com.novelrealm.client.model.PostContentResponse
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.client.model.SocialReplyResponse
import com.novelrealm.client.model.UserResponse
import com.novelrealm.mobile.core.data.account.RestrictionChange
import com.novelrealm.mobile.core.data.publication.PostChange
import com.novelrealm.mobile.core.data.publication.withoutPublication
import com.novelrealm.mobile.core.ui.noticequeue.PendingCommit
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.paging.NextPage

/**
 * A post's page: the post, its replies, the [reply] being written and why the last one did not leave, [replyError], the
 * reply just [sent], the reply [landed] first since the page opened, the one a notification leads to once [reached],
 * what the member did to it, [me] for the avatar of the reply bar, [notice], a failure that undid what the member saw
 * happen at once, such as a heart, [deleting], the deletion waiting for its « Annuler », and [removingReplies], the
 * replies whose removal waits for theirs, each with the place it held in the list. [nextPage] says how the reading of
 * the replies goes, the first ones included, and [error] why the post itself, or what was done to it, failed.
 */
data class PostUiState(
    val busy: Boolean = false,
    val refreshing: Boolean = false,
    val sendingReply: Boolean = false,
    val post: SocialPostResponse? = null,
    val revealed: Boolean = false,
    val revealedContent: PostContentResponse? = null,
    val replies: List<SocialReplyResponse> = emptyList(),
    val nextPage: NextPage = NextPage(),
    val repliesLoaded: Boolean = false,
    val reply: String = "",
    val replyError: UiText? = null,
    val sent: Long? = null,
    val landed: Long? = null,
    val reached: Long? = null,
    val removed: PostModeration? = null,
    val failed: PostAction? = null,
    val error: UiText? = null,
    val me: UserResponse? = null,
    val notice: UiText? = null,
    val deleting: List<PendingCommit<Long>> = emptyList(),
    val removingReplies: List<PendingCommit<IndexedValue<SocialReplyResponse>>> = emptyList(),
)

internal typealias ReplySlice = CursorPageResponseSocialReplyResponse

internal fun PostUiState.display(row: SocialPostResponse): SocialPostResponse {
    val content = revealedContent?.takeIf { row.spoilerHidden && !row.deleted && !row.attachmentDeleted }
        ?: return row

    return row.copy(content = content, spoilerHidden = false)
}

internal fun PostUiState.hearted(reacted: Boolean, count: Long): PostUiState =
    copy(post = post?.copy(reacted = reacted, reactionCount = count), notice = null)

internal fun PostUiState.pendingWithdrawal(): PostUiState =
    if (deleting.isEmpty()) this else copy(post = post?.withoutPublication(), revealedContent = null)

/**
 * Returning from a profile must never redisplay the replies of the member blocked or muted there, even from a response
 * already in flight. A block closes the post of its author too; a muted author's post, opened on purpose, stays.
 */
internal fun PostUiState.afterRestrictions(changes: Collection<RestrictionChange>): PostUiState {
    val current = post ?: return this
    val authors = changes.filter { it.active }.mapTo(mutableSetOf()) { it.memberId }
    val kept = replies.filterNot { it.author.id in authors }
    val dropped = replies.size - kept.size

    return if (changes.any { it.blocks && it.memberId == current.author.id }) {
        PostUiState(removed = PostModeration.Block)
    } else {
        copy(replies = kept, post = current.copy(replyCount = (current.replyCount - dropped).coerceAtLeast(0)))
    }
}

internal fun PostUiState.afterRemoval(change: PostChange.Removal): PostUiState {
    val previous = post?.takeIf(change::matches) ?: return this

    // If the read failed, the fallback must also keep a thread whose last reply can still be restored.
    val confirmed = previous.copy(replyCount = previous.replyCount + removingReplies.size)
    val remaining = change.remaining(confirmed)?.let { excludingPendingReplies(it) }

    return copy(post = remaining, removed = PostModeration.Delete.takeIf { remaining == null },
        revealedContent = null, revealed = revealed && remaining?.spoilerHidden == false)
}

/** A page reloaded after a lost response may already count this reply, even below its first page. */
internal fun PostUiState.withConfirmedReply(row: SocialReplyResponse): PostUiState {
    if (replies.any { it.id == row.id }) return copy(reply = "", sent = row.id, landed = row.id)

    val older = nextPage.cursor != null && replies.lastOrNull()?.let { it.id > row.id } == true

    return copy(replies = listOf(row) + replies, reply = "", sent = row.id, landed = row.id,
        post = if (older) post else post?.copy(replyCount = post.replyCount + 1))
}

/**
 * The newest replies of the server, over the older ones the page already shows. They are dropped when [page] does not
 * reach them, as replies would be missing in between. A reply of the member does not count as reached: once sent, it
 * stands on top of the page without those that came just before it.
 */
internal fun PostUiState.withNewest(page: ReplySlice): PostUiState {
    val pending = removingReplies.map { it.key.value.id }
    val fresh = page.items.filterNot { it.id in pending }
    val oldest = page.items.lastOrNull()?.id?.takeIf { page.nextCursor != null }
    val (reached, older) = replies.partition { oldest == null || it.id >= oldest }
    val joined = reached.any { !it.mine } && older.isNotEmpty()

    return copy(replies = if (joined) fresh + older else fresh,
        nextPage = NextPage(if (joined) nextPage.cursor else page.nextCursor),
        landed = fresh.firstOrNull()?.id?.takeIf { it != replies.firstOrNull()?.id } ?: landed)
}
