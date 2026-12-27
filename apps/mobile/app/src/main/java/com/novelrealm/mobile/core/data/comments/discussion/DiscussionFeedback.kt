package com.novelrealm.mobile.core.data.comments.discussion

import com.novelrealm.client.model.CommentVotesResponse
import com.novelrealm.mobile.core.data.comments.draft.CommentField
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.dataOrNull
import com.novelrealm.mobile.core.ui.comment.actions.afterVote
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionAction
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionUiState
import com.novelrealm.mobile.core.ui.comment.discussion.message
import com.novelrealm.mobile.core.ui.comment.discussion.withDeleted
import com.novelrealm.mobile.core.ui.comment.discussion.withReactions
import com.novelrealm.mobile.core.ui.comment.discussion.withVotes
import com.novelrealm.mobile.core.ui.comment.reaction.ReactorsDetails
import com.novelrealm.mobile.core.ui.comment.thread.votesOf
import com.novelrealm.mobile.core.ui.discussion.COMMENT_REMOVED
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.core.ui.noticequeue.DeferredCommits
import com.novelrealm.mobile.core.ui.noticequeue.ImmediateGesture
import com.novelrealm.mobile.core.ui.noticequeue.ImmediateGestures
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

internal class DiscussionFeedback(
    private val source: DiscussionSource<*>,
    host: DiscussionHost,
    private val field: () -> CommentField?,
) {
    private val current = host.current
    private val update = host.update
    private val scope = host.scope
    private val votes = ImmediateGestures<Long>(scope)
    private val removals = DeferredCommits<Long>(scope) { pending -> update { it.copy(removals = pending) } }
    private var listing: Job? = null

    fun onAction(action: DiscussionAction.Feedback) {
        when (action) {
            is DiscussionAction.Seen -> scope.launch { source.markSeen(action.commentId) }
            is DiscussionAction.FinishRemoval -> removals.resolve(action.noticeId, action.undo)
            is DiscussionAction.Delete -> field()?.let { delete(it, action.id) }
            is DiscussionAction.React -> react(action)
            is DiscussionAction.Vote -> vote(action)
            is DiscussionAction.Reactors -> reactors(action.commentId)
        }
    }

    private fun delete(at: CommentField, id: Long) {
        if (current().threads.message(id)?.mayRemove != true) return

        removals.stage(id, COMMENT_REMOVED) {
            when (val result = source.delete(id)) {
                is ApiResult.Success -> {
                    val visible = field()?.name == at.name
                    val counted = !visible || current().holds(id)

                    if (visible) update { it.withDeleted(id) }

                    if (counted) at.countChanged(-1)
                }
                is ApiResult.Error -> update { it.copy(actionError = result.toUiText()) }
            }
        }
    }

    private fun vote(action: DiscussionAction.Vote) {
        val before = current().threads.firstNotNullOfOrNull { it.votesOf(action.commentId) } ?: return

        votes.run(before.commentId, ImmediateGesture(
            show = { update { it.voted(before.afterVote(action.value)).copy(actionError = null) } },
            undo = { refusal -> update { it.voted(before).copy(actionError = refusal.toUiText()) } },
            send = { source.vote(before.commentId, action.value, before.myVote != action.value) },
        )) { confirmed -> update { it.voted(confirmed) } }
    }

    private fun react(action: DiscussionAction.React) {
        val message = current().threads.message(action.commentId) ?: return
        val active = action.emoji !in message.myReactions

        update { it.copy(actionError = null) }
        scope.launch {
            when (val result = source.react(action.commentId, action.emoji, active)) {
                is ApiResult.Success -> update { it.copy(threads = it.threads.withReactions(result.data)) }
                is ApiResult.Error -> update { it.copy(actionError = result.toUiText()) }
            }
        }
    }

    fun reactors(id: Long?) {
        listing?.cancel()
        update { it.copy(reactorsId = id, reactors = ReactorsDetails()) }

        if (id == null) return

        listing = scope.launch {
            val result = source.reactors(id)
            ensureActive()
            update { it.copy(reactors = ReactorsDetails(result.dataOrNull(), failed = result is ApiResult.Error)) }
        }
    }
}

private fun DiscussionUiState.voted(votes: CommentVotesResponse) = copy(threads = threads.withVotes(votes))
