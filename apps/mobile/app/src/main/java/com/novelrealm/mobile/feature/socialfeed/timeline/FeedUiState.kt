package com.novelrealm.mobile.feature.socialfeed.timeline

import com.novelrealm.client.model.ReportReason
import com.novelrealm.client.model.SocialPostKind
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.ui.block.BlockPrompt
import com.novelrealm.mobile.core.data.account.Restriction
import com.novelrealm.mobile.core.data.account.RestrictionChange
import com.novelrealm.mobile.core.data.outbox.OutboxPost
import com.novelrealm.mobile.core.data.publication.PostChange
import com.novelrealm.mobile.core.data.publication.after
import com.novelrealm.mobile.core.data.publication.samePublication
import com.novelrealm.mobile.core.data.publication.withRevealedContent
import com.novelrealm.mobile.core.data.publication.withoutPublication
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeResult
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.noticequeue.PendingCommit
import com.novelrealm.mobile.core.ui.noticequeue.keys
import com.novelrealm.mobile.core.ui.noticequeue.notices
import com.novelrealm.mobile.feature.socialfeed.paging.merging

/** The page after the posts shown: nothing asked, on its way, or failed, which the end of the list says. */
sealed interface OlderPage {
    data object Idle : OlderPage
    data object Loading : OlderPage
    data class Failed(val error: UiText) : OlderPage
}

data class FeedUiState(
    val posts: List<SocialPostResponse> = emptyList(),
    val pending: List<SocialPostResponse> = emptyList(),
    val cursor: String? = null,
    val loaded: Boolean = false,
    val busy: Boolean = false,
    val error: UiText? = null,
    val removed: Set<Long> = emptySet(),
    val silenced: Set<Long> = emptySet(),
    val notices: List<NrNotice> = emptyList(),
    val deleting: List<PendingCommit<Long>> = emptyList(),
    val abandoning: List<PendingCommit<String>> = emptyList(),
    val reporting: SocialPostResponse? = null,
    val blocking: BlockPrompt? = null,
    val outbox: List<OutboxPost> = emptyList(),
    val sentId: Long? = null,
    val awaitsSent: Boolean = false,
    val revealed: Map<Long, SocialPostResponse> = emptyMap(),
    val pulling: Boolean = false,
    val older: OlderPage = OlderPage.Idle,
) {
    /** The page after comes on its own while the member scrolls; once it failed, only when they ask for it again. */
    val canLoadMore get() = cursor != null && !busy && older !is OlderPage.Failed

    val visible: List<SocialPostResponse> get() {
        val withdrawn = deleting.keys()

        return posts.mapNotNull { post ->
            when {
                post.id in removed || post.author.id in silenced -> null
                post.id in withdrawn -> post.takeIf { it.replyCount > 0 }?.withoutPublication()
                else -> post.withRevealedContent(revealed[post.id])
            }
        }
    }

    val shownOutbox: List<OutboxPost> get() {
        val abandoned = abandoning.keys()

        return outbox.filterNot { it.key in abandoned }
    }

    val shownNotices: List<NrNotice> get() = deleting.notices() + abandoning.notices() + notices

    /**
     * The answer replaces the post the member asked for, even when its author edited it since the page loaded. A reveal
     * sent before a withdrawal cannot replace the surviving discussion or caption.
     */
    internal fun revealing(original: SocialPostResponse, open: SocialPostResponse): FeedUiState {
        if (visible.none(original::samePublication)) return this

        val updated = if (original.spoilerHidden) edit(open.id) { open } else this

        return updated.copy(revealed = revealed + (open.id to open))
    }

    /** A mute hides the posts of its member for as long as it lasts, even those an older page brings back. */
    internal fun afterRestriction(change: RestrictionChange): FeedUiState = when {
        change.restriction != Restriction.Mute -> this
        change.active -> copy(silenced = silenced + change.memberId)
        else -> copy(silenced = silenced - change.memberId)
    }

    val sending: Boolean get() = shownOutbox.isNotEmpty()
}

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
    is PostChange.Published -> withSent(change.post)
    is PostChange.Edited, is PostChange.Reacted, is PostChange.Replied -> after(change)
    is PostChange.Visibility -> if (change.hidden) copy(removed = removed + change.id,
        pending = pending.filterNot { it.id == change.id }) else copy(removed = removed - change.id)
    is PostChange.Removal -> after(change).copy(revealed = revealed.filterValues { !change.matches(it) })
}

private fun FeedUiState.after(change: PostChange): FeedUiState =
    copy(posts = posts.after(change), pending = pending.after(change))

/**
 * A post the member just published shows on top; the list goes up to it, unless it was shared from the page of a
 * novel, where the member still is.
 */
private fun FeedUiState.withSent(post: SocialPostResponse): FeedUiState =
    if (post.id in removed) this else copy(posts = posts.merging(listOf(post)), loaded = true,
        error = error.takeIf { loaded },
        sentId = post.id.takeUnless { post.kind == SocialPostKind.REVIEW } ?: sentId)

sealed interface FeedAction {
    data object Refresh : FeedAction
    data object Poll : FeedAction
    data object More : FeedAction
    data object ShowArrivals : FeedAction
    data class Opening(val post: SocialPostResponse) : FeedAction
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
    data class Say(val message: UiText) : FeedAction
}
