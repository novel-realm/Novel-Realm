package com.novelrealm.mobile.feature.socialfeed.timeline

import com.novelrealm.client.model.ReportReason
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.data.account.MemberCommand
import com.novelrealm.mobile.core.data.account.MemberRepository
import com.novelrealm.mobile.core.data.account.RelationshipRepository
import com.novelrealm.mobile.core.data.outbox.PostOutboxRepository
import com.novelrealm.mobile.core.data.publication.SocialPublicationRepository
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeResult
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.ui.noticequeue.DeferredCommits
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** What the Fil acts on besides its pages: the posts, the members, the profile and the post on its way. */
internal data class FeedServices(
    val publications: SocialPublicationRepository,
    val relationships: RelationshipRepository,
    val members: MemberRepository,
    val outbox: PostOutboxRepository,
)

/** A post deletion waits for undo. Changes to visibility are applied directly after the server agrees. */
internal class FeedModeration(
    private val scope: CoroutineScope,
    private val services: FeedServices,
    private val state: StateFlow<FeedUiState>,
    private val change: ((FeedUiState) -> FeedUiState) -> Unit,
) {
    private val actions = mutableMapOf<String, () -> Unit>()
    private val deletions = DeferredCommits<Long>(scope) { pending -> change { it.copy(deleting = pending) } }
    private var notices = 0

    /** « Impossible d'actualiser le fil » with « Réessayer », which runs [retry]. */
    fun offerRetry(retry: () -> Unit) = say(UiText.Resource(R.string.feed_refresh_failed_message), retry)

    fun onAction(action: FeedAction) {
        when (action) {
            is FeedAction.Delete -> delete(action.post)
            is FeedAction.Hide -> hide(action.post)
            is FeedAction.Mute -> mute(action.post)
            is FeedAction.Pin -> act({ services.members.pin(action.post.id) })
            is FeedAction.AskReport -> change { it.copy(reporting = action.post) }
            is FeedAction.Report -> report(action.reason)
            is FeedAction.AskBlock -> change { it.copy(blocking = action.post) }
            FeedAction.Block -> block()
            is FeedAction.Noticed -> noticed(action.id, action.result)
            else -> Unit
        }
    }

    private fun delete(post: SocialPostResponse) {
        deletions.stage(post.id, UiText.Resource(R.string.feed_post_deleted_message)) {
            val result = services.publications.withdrawPost(post.id)

            if (result is ApiResult.Error) say(UiText.Resource(R.string.feed_delete_failed_message))
        }
    }

    private fun hide(post: SocialPostResponse) = act({ services.publications.hidePost(post, true) }) {
        say(UiText.Resource(R.string.feed_post_hidden_message), {
            act({ services.publications.hidePost(post, false) })
        }, UiText.Resource(R.string.common_undo))
    }

    private fun mute(post: SocialPostResponse) {
        act({ services.relationships.change(post.author.id, MemberCommand.Mute) })
    }

    private fun report(reason: ReportReason) {
        val post = state.value.reporting ?: return

        change { it.copy(reporting = null) }
        act({ services.publications.reportPost(post, reason) })
    }

    private fun block() {
        val post = state.value.blocking ?: return

        change { it.copy(blocking = null) }
        act({ services.relationships.change(post.author.id, MemberCommand.Block) })
    }

    /** Runs [call], then [done] when the server agreed, else says it failed. */
    private fun act(call: suspend () -> ApiResult<*>, done: () -> Unit = {}) {
        scope.launch {
            when (call()) {
                is ApiResult.Success -> done()
                is ApiResult.Error -> say(UiText.Resource(R.string.feed_action_failed_message))
            }
        }
    }

    private fun noticed(id: String, result: NrNoticeResult) {
        if (deletions.resolve(id, result == NrNoticeResult.Performed)) return

        change { current -> current.copy(notices = current.notices.filterNot { it.id == id }) }

        val perform = actions.remove(id) ?: return

        if (result == NrNoticeResult.Performed) perform()
    }

    fun say(message: UiText, perform: (() -> Unit)? = null, action: UiText = UiText.Resource(R.string.common_retry)) {
        notices++

        val id = "feed-$notices"
        val label = perform?.let {
            actions[id] = it
            action
        }

        change { it.copy(notices = it.notices + NrNotice(id, message, label)) }
    }
}
