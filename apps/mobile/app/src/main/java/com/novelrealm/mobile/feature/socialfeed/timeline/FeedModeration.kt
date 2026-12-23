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
import com.novelrealm.mobile.core.network.isGone
import com.novelrealm.mobile.core.ui.block.BlockPrompt
import com.novelrealm.mobile.core.ui.error.toUiText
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

/**
 * The deletion of a post and the end of a failed one wait for undo. Changes to visibility are applied directly after
 * the server agrees.
 */
internal class FeedModeration(
    private val scope: CoroutineScope,
    private val services: FeedServices,
    private val state: StateFlow<FeedUiState>,
    private val change: ((FeedUiState) -> FeedUiState) -> Unit,
) {
    private val actions = mutableMapOf<String, () -> Unit>()
    private val deletions = DeferredCommits<Long>(scope) { pending -> change { it.copy(deleting = pending) } }
    private val abandons = DeferredCommits<String>(scope) { pending -> change { it.copy(abandoning = pending) } }
    private var notices = 0

    /** « Impossible d'actualiser le fil » with « Réessayer », which runs [retry]. */
    fun offerRetry(retry: () -> Unit) = say(UiText.Resource(R.string.feed_refresh_failed_message), retry)

    fun onAction(action: FeedAction) {
        when (action) {
            is FeedAction.Delete -> delete(action.post)
            is FeedAction.AbandonOutbox -> abandon(action.key)
            is FeedAction.Hide -> hide(action.post)
            is FeedAction.Mute -> act({ services.relationships.change(action.post.author.id, MemberCommand.Mute) })
            is FeedAction.Pin -> act({ services.members.pin(action.post.id) })
            is FeedAction.AskReport -> change { it.copy(reporting = action.post) }
            is FeedAction.Report -> report(action.reason)
            is FeedAction.AskBlock -> change { state ->
                state.copy(blocking = action.post?.author?.let { BlockPrompt(it.id, it.pseudo) })
            }
            FeedAction.Block -> block()
            is FeedAction.Noticed -> noticed(action.id, action.result)
            else -> Unit
        }
    }

    private fun delete(post: SocialPostResponse) {
        deletions.stage(post.id, UiText.Resource(R.string.feed_post_deleted_message)) {
            withdraw(post)
        }
    }

    private suspend fun withdraw(post: SocialPostResponse) {
        val result = services.publications.withdrawPost(post.id)

        if (result is ApiResult.Error) refused(result) { scope.launch { withdraw(post) } }
    }

    private fun abandon(key: String) {
        abandons.stage(key, UiText.Resource(R.string.feed_outbox_abandoned_message)) { services.outbox.abandon(key) }
    }

    private fun hide(post: SocialPostResponse) = act({ services.publications.hidePost(post, true) }) {
        say(UiText.Resource(R.string.feed_post_hidden_message), {
            act({ services.publications.hidePost(post, false) })
        }, UiText.Resource(R.string.common_undo))
    }

    private fun report(reason: ReportReason) {
        val post = state.value.reporting ?: return

        change { it.copy(reporting = null) }
        act({ services.publications.reportPost(post, reason) })
    }

    private fun block() {
        val prompt = state.value.blocking?.takeUnless { it.busy } ?: return

        change { it.copy(blocking = prompt.copy(busy = true, error = null)) }
        scope.launch {
            val refusal = services.relationships.change(prompt.memberId, MemberCommand.Block) as? ApiResult.Error
            change { it.copy(blocking = refusal?.let { error -> prompt.copy(error = error.toUiText()) }) }
        }
    }

    /** Runs [call], then [done] when the server agreed, else says why it did not, with « Réessayer ». */
    private fun act(call: suspend () -> ApiResult<*>, done: () -> Unit = {}) {
        scope.launch {
            when (val result = call()) {
                is ApiResult.Success -> done()
                is ApiResult.Error -> refused(result) { act(call, done) }
            }
        }
    }

    private fun noticed(id: String, result: NrNoticeResult) {
        val undone = result == NrNoticeResult.Performed

        if (deletions.resolve(id, undone) || abandons.resolve(id, undone)) return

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

/** Why the server did not do it, with « Réessayer », unless the post is gone, which no other try changes. */
private fun FeedModeration.refused(error: ApiResult.Error, retry: () -> Unit) =
    say(error.toUiText(), retry.takeUnless { error.isGone })
