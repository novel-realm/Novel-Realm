package com.novelrealm.mobile.feature.socialfeed.timeline

import com.novelrealm.client.model.ReportReason
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.ui.error.catalogueText
import com.novelrealm.mobile.core.data.outbox.OutboxPost
import com.novelrealm.mobile.core.data.publication.PostChange
import com.novelrealm.mobile.core.data.publication.withoutPublication
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeResult
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.error.withoutStatusText
import com.novelrealm.mobile.R
import androidx.annotation.StringRes
import com.novelrealm.mobile.core.ui.noticequeue.PendingCommit
import com.novelrealm.mobile.core.ui.noticequeue.keys
import com.novelrealm.mobile.core.ui.noticequeue.notices
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import java.net.HttpURLConnection.HTTP_GONE
import java.net.HttpURLConnection.HTTP_NOT_FOUND

enum class FeedScope(@StringRes val label: Int) {
    Following(R.string.feed_following_label), Community(R.string.feed_community_label),
}

/** The page after the posts shown: nothing asked, on its way, or failed, which the end of the list says. */
enum class OlderPage { Idle, Loading, Failed }

/**
 * A tab of the Fil: its posts, the arrivals waiting above them, the page after, and what the member did to it on this
 * device: the runs of hidden posts they opened, the posts they revealed, the posts they removed or hid, the members
 * they silenced, the errors and retries, the deletions [deleting] still waiting for their « Annuler », the
 * post they report or whose author they block, the posts on their way or failed, and [sentId], the post the member
 * sent last. [pulling] while a pull to refresh waits for its page; [older] while the page after loads or once it
 * failed; [remembered] is the tab the Fil last showed.
 */
data class FeedUiState(
    val posts: List<SocialPostResponse> = emptyList(),
    val pending: List<SocialPostResponse> = emptyList(),
    val cursor: String? = null,
    val loaded: Boolean = false,
    val busy: Boolean = false,
    val error: UiText? = null,
    val opened: Set<Long> = emptySet(),
    val removed: Set<Long> = emptySet(),
    val silenced: Set<Long> = emptySet(),
    val notices: List<NrNotice> = emptyList(),
    val deleting: List<PendingCommit<Long>> = emptyList(),
    val reporting: SocialPostResponse? = null,
    val blocking: SocialPostResponse? = null,
    val outbox: List<OutboxPost> = emptyList(),
    val sentId: Long? = null,
    val revealed: Map<Long, SocialPostResponse> = emptyMap(),
    val pulling: Boolean = false,
    val older: OlderPage = OlderPage.Idle,
    val remembered: FeedScope? = null,
) {
    val canLoadMore get() = cursor != null && !busy && error == null

    val visible: List<SocialPostResponse> get() {
        val withdrawn = deleting.keys()

        return posts.mapNotNull { post ->
            when {
                post.id in removed || post.author.id in silenced -> null
                post.id in withdrawn -> post.takeIf { it.replyCount > 0 }?.withoutPublication()
                else -> shown(post)
            }
        }
    }

    /** The snackbars of the tab: the deletions with their « Annuler », then the other notices. */
    val shownNotices: List<NrNotice> get() = deleting.notices() + notices

    /** A reveal sent before a withdrawal cannot replace the surviving discussion or caption. */
    internal fun revealing(original: SocialPostResponse, open: SocialPostResponse): FeedUiState {
        val unchanged = visible.any {
            it.id == original.id && it.deleted == original.deleted && it.attachmentDeleted == original.attachmentDeleted
        }

        if (!unchanged) return this

        val updated = if (original.spoilerHidden) edit(open.id) { open } else this

        return updated.copy(revealed = revealed + (open.id to open))
    }

    /**
     * [post] as the member revealed it, which a later page, veiled again, keeps: its content, and its book, whose
     * chapter title a veiled post leaves out and its card prints.
     */
    private fun shown(post: SocialPostResponse): SocialPostResponse {
        val open = revealed[post.id]?.takeIf {
            post.spoilerHidden && post.deleted == it.deleted && post.attachmentDeleted == it.attachmentDeleted
        } ?: return post

        return post.copy(content = open.content, book = open.book ?: post.book, spoilerHidden = false)
    }

    val rows: List<FeedRow> get() = feedRows(visible, opened)

    val sending: Boolean get() = outbox.isNotEmpty()

    /** Read to the end: no page left after the last post. */
    val caughtUp: Boolean get() = loaded && cursor == null && error == null && visible.isNotEmpty()
}

/** A row of the Fil: a post, or a run of posts beyond the reader's progress folded into one line. */
sealed interface FeedRow {
    val key: String

    data class Single(val post: SocialPostResponse) : FeedRow {
        override val key get() = "post-${post.id}"
    }

    data class Veiled(val posts: List<SocialPostResponse>) : FeedRow {
        override val key get() = "run-${posts.first().id}"
    }
}

/**
 * Folds every run of two hidden posts or more into one row, unless the reader opened it: revealing one of its posts
 * must not fold the others again.
 */
internal fun feedRows(posts: List<SocialPostResponse>, opened: Set<Long>): List<FeedRow> {
    val rows = mutableListOf<FeedRow>()
    val run = mutableListOf<SocialPostResponse>()
    val close = {
        if (run.size >= RUN_FROM && run.none { it.id in opened }) rows += FeedRow.Veiled(run.toList())
        else run.mapTo(rows) { FeedRow.Single(it) }

        run.clear()
    }

    posts.forEach { post ->
        if (post.spoilerHidden) run += post
        else {
            close()
            rows += FeedRow.Single(post)
        }
    }

    close()

    return rows
}

/** The Fil of a member who follows no one who posts opens on « Communauté ». */
internal fun firstScope(following: FeedUiState): FeedScope? = when {
    !following.loaded -> null
    following.posts.any { !it.mine } -> FeedScope.Following
    else -> FeedScope.Community
}

/** Every post [id] of the tab, in the list and above it, changed by [change]. */
private fun FeedUiState.edit(id: Long, change: (SocialPostResponse) -> SocialPostResponse): FeedUiState {
    val apply = { rows: List<SocialPostResponse> -> rows.map { if (it.id == id) change(it) else it } }

    return copy(posts = apply(posts), pending = apply(pending))
}

/** The heart of [id] as the member just tapped it, before the server answers. */
internal fun FeedUiState.toggledHeart(id: Long): FeedUiState = edit(id) {
    it.copy(reacted = !it.reacted, reactionCount = (it.reactionCount + if (it.reacted) -1 else 1).coerceAtLeast(0))
}

internal fun FeedUiState.hearted(id: Long, reacted: Boolean, count: Long): FeedUiState =
    edit(id) { it.copy(reacted = reacted, reactionCount = count) }

/** What another screen did to a post, applied here at once. */
internal fun FeedUiState.applied(change: PostChange): FeedUiState = when (change) {
    is PostChange.Reacted -> hearted(change.id, change.reacted, change.count)
    is PostChange.Replied -> edit(change.id) { it.copy(replyCount = change.count) }
    is PostChange.Visibility -> if (change.hidden) copy(removed = removed + change.id,
        pending = pending.filterNot { it.id == change.id }) else copy(removed = removed - change.id)
    is PostChange.Removal -> afterRemoval(change)
}

private fun FeedUiState.afterRemoval(change: PostChange.Removal): FeedUiState =
    copy(posts = posts.afterRemoval(change), pending = pending.afterRemoval(change),
        revealed = revealed.filterValues { !change.matches(it) })

internal fun List<SocialPostResponse>.afterRemoval(change: PostChange.Removal): List<SocialPostResponse> =
    mapNotNull { post -> if (change.matches(post)) change.remaining(post) else post }

internal fun ApiResult.Error.feedMessage(): UiText = catalogueText() ?: when (code) {
    null -> withoutStatusText(UiText.Resource(R.string.error_network_unreachable_message))
    HTTP_FORBIDDEN, HTTP_NOT_FOUND, HTTP_GONE -> UiText.Resource(R.string.feed_post_unavailable_message)
    else -> UiText.Resource(R.string.error_request_failed_message)
}

internal fun SocialPostResponse.isLaterThan(other: SocialPostResponse): Boolean {
    val order = java.time.Instant.parse(publishedAt).compareTo(java.time.Instant.parse(other.publishedAt))

    return order > 0 || order == 0 && id > other.id
}

internal fun FeedUiState.refreshed(rows: List<SocialPostResponse>, next: String?): FeedUiState {
    if (!loaded) return copy(posts = rows, cursor = next, loaded = true)

    val first = posts.firstOrNull()
    val arrivals = rows.takeWhile { first == null || it.isLaterThan(first) }.filterNot { it.mine }
    val visible = rows.filter { it !in arrivals }
    val tail = rows.lastOrNull()
    val older = if (next != null && tail != null) posts.filter { tail.isLaterThan(it) } else emptyList()

    val pendingRows = arrivals.filterNot { it.id in removed || it.author.id in silenced }

    return copy(posts = visible + older, pending = pendingRows, cursor = if (older.isEmpty()) next else cursor)
}

sealed interface FeedAction {
    data object Refresh : FeedAction
    data object Poll : FeedAction
    data object More : FeedAction
    data object ShowArrivals : FeedAction
    data object Retry : FeedAction
    data class Replace(val post: SocialPostResponse) : FeedAction
    data class Expand(val posts: List<Long>) : FeedAction
    data class Delete(val post: SocialPostResponse) : FeedAction
    data class Hide(val post: SocialPostResponse) : FeedAction
    data class Mute(val post: SocialPostResponse) : FeedAction
    data class Pin(val post: SocialPostResponse) : FeedAction
    data class AskReport(val post: SocialPostResponse?) : FeedAction
    data class Report(val reason: ReportReason) : FeedAction
    data class AskBlock(val post: SocialPostResponse?) : FeedAction
    data object Block : FeedAction
    data class Noticed(val id: String, val result: NrNoticeResult) : FeedAction
    data class RetryOutbox(val key: String) : FeedAction
    data class AbandonOutbox(val key: String) : FeedAction
    data class React(val post: SocialPostResponse) : FeedAction
    data class Reveal(val post: SocialPostResponse) : FeedAction
    data object Pull : FeedAction
    data class Shown(val scope: FeedScope) : FeedAction
    data class Say(val message: UiText) : FeedAction
}

private const val RUN_FROM = 2
