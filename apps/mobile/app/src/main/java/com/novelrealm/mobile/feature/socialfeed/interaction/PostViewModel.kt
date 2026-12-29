package com.novelrealm.mobile.feature.socialfeed.interaction

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.client.model.ReportReason
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.account.MemberCommand
import com.novelrealm.mobile.core.data.account.Restriction
import com.novelrealm.mobile.core.data.comments.discussion.DiscussionHost
import com.novelrealm.mobile.core.data.comments.post.PostDiscussionStore
import com.novelrealm.mobile.core.data.publication.PostChange
import com.novelrealm.mobile.core.data.publication.PostViewer
import com.novelrealm.mobile.core.data.publication.SocialPublicationRepository
import com.novelrealm.mobile.core.data.publication.after
import com.novelrealm.mobile.core.data.publication.samePublication
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.isGone
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionAction
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionUiState
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.core.ui.noticequeue.DeferredCommits
import com.novelrealm.mobile.core.ui.noticequeue.ImmediateGesture
import com.novelrealm.mobile.core.ui.noticequeue.ImmediateGestures
import com.novelrealm.mobile.di.appContainer
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class PostViewModel internal constructor(
    private val posts: SocialPublicationRepository,
    private val viewer: PostViewer,
    comments: PostDiscussionStore,
) : ViewModel() {
    private val relationships = viewer.relationships
    private val state = MutableStateFlow(PostUiState())
    val uiState: StateFlow<PostUiState> = state.asStateFlow()
    private val host = DiscussionHost(viewModelScope, state.subscriptionCount,
        { state.value.discussion }, ::updateComments)
    private val discussion = PostDiscussion(comments, uiState, host)
    internal val books = viewer.library?.create(viewModelScope) { message ->
        state.update { it.copy(notice = message) }
    }

    private val withdrawals = DeferredCommits<Long>(viewModelScope) { pending ->
        state.update { it.copy(deleting = pending) }
    }

    private val hearts = ImmediateGestures<Long>(viewModelScope)
    private val blocked = mutableSetOf<Long>()
    private var read: Job? = null
    private var recentEdit: PostChange.Edited? = null

    init {
        viewModelScope.launch {
            relationships.restrictionChanges.collect { change ->
                if (change.restriction == Restriction.Block) {
                    if (change.active) blocked += change.memberId else blocked -= change.memberId
                }

                if (state.value.post?.author?.id in blocked) {
                    state.value = PostUiState(removed = PostModeration.Block)
                    discussion.sync()
                } else discussion.restrict(change)
            }
        }

        viewModelScope.launch { relationships.reportedPostComments.collect(discussion::reported) }
        viewModelScope.launch {
            posts.changes.filterIsInstance<PostChange.Edited>().collect { change ->
                if (change.post.id == state.value.post?.id) {
                    recentEdit = change
                    state.update { it.copy(post = it.post?.after(change)) }
                }
            }
        }

        viewModelScope.launch {
            posts.changes.filterIsInstance<PostChange.Removal>().collect { change ->
                val row = state.value.post ?: return@collect

                if (change.matches(row) && change.remaining(row) != row) {
                    read?.cancel()
                    state.update { it.afterRemoval(change).copy(busy = false, refreshing = false) }

                    if (!state.value.open) discussion.sync()
                }
            }
        }
    }

    fun onAction(action: PostAction) {
        if (state.value.removed != null) return

        when (action) {
            is PostAction.Withdraw -> withdrawals.stage(action.post.id,
                UiText.Resource(R.string.feed_post_deleted_message)) {
                val delete = PostAction.Moderate(action.post, PostModeration.Delete)

                delete.applyResult(posts.withdrawPost(delete.post.id)) { afterRemoval(it) }
            }
            is PostAction.ResolveWithdrawal -> withdrawals.resolve(action.noticeId, action.undo)
            is PostAction.React -> react(action)
            is PostAction.Comment -> comment(action.action)
            PostAction.Unveil -> {
                state.update { it.copy(unveiled = true) }
                discussion.sync()
                state.value.post?.id?.let { viewModelScope.launch { viewer.markRead(it) } }
            }
            PostAction.ClearError -> state.update { it.copy(error = null, failed = null) }
            PostAction.ClearNotice -> state.update { it.copy(notice = null) }
            else -> submit(action)
        }
    }

    private fun comment(action: DiscussionAction) {
        val retry = state.value.failed as? PostAction.Read

        if (action == DiscussionAction.Retry && retry != null) submit(retry) else discussion.dispatch(action)
    }

    private fun updateComments(change: (DiscussionUiState) -> DiscussionUiState) {
        val count = state.value.post?.replyCount
        val page = discussion.apply(change)
        state.value = page

        val row = page.post ?: return

        if (count != row.replyCount) {
            if (row.deleted && row.replyCount == 0L) posts.announce(PostChange.Withdrawn(row.id))
            else posts.announce(PostChange.Replied(row.id, row.replyCount))
        }
    }

    private fun submit(action: PostAction) {
        if (action == PostAction.Poll && !state.value.canPoll) return

        if (state.value.busy) {
            val interrupt = read?.takeIf { action is PostAction.Moderate } ?: return

            interrupt.cancel()
        }

        state.update { it.copy(busy = true, refreshing = action == PostAction.Refresh, error = null, failed = null) }

        val job = viewModelScope.launch {
            try {
                if (action is PostAction.Moderate) applyModeration(action) else load(action)
            } finally {
                if (isActive) state.update { it.copy(busy = false, refreshing = false) }
            }
        }

        read = job.takeUnless { action is PostAction.Moderate }
    }

    private suspend fun applyModeration(action: PostAction.Moderate) {
        action.applyResult(moderate(action)) {
            if (action.command in STAYING) this else copy(removed = action.command)
        }

        if (!state.value.open) discussion.sync()
    }

    private suspend fun load(action: PostAction) {
        val request = action as? PostAction.Read
        val id = request?.id ?: state.value.post?.id ?: return
        val reveal = request?.reveal == true
        val preview = if (state.value.post == null) viewer.takePreview(id) else null

        if (preview != null) state.update { it.updated(preview, reveal) }

        recentEdit = recentEdit?.takeIf { it.pending }

        val result = posts.socialPost(id, reveal)
        coroutineContext.ensureActive()

        val row = when (result) {
            is ApiResult.Success -> recentEdit?.let(result.data::after) ?: result.data
            is ApiResult.Error -> return readFailed(id, action, result, preview != null)
        }

        // The reveal endpoint bypasses the reading gate even if the post changed since the tap.
        if (reveal && state.value.post?.samePublication(row) == false) {
            load(PostAction.Read(id, false))
        } else showPost(row, reveal, markRead = action != PostAction.Poll)
    }

    private fun showPost(row: SocialPostResponse, reveal: Boolean, markRead: Boolean) {
        val withdrawn = row.deleted && state.value.post?.deleted == false
        state.update {
            if (row.author.id in blocked) PostUiState(removed = PostModeration.Block)
            else it.updated(row, reveal)
        }

        discussion.sync()

        if (withdrawn) posts.announce(PostChange.Withdrawn(row.id, row))

        if (markRead && state.value.open) viewModelScope.launch { viewer.markRead(row.id) }
    }

    private fun readFailed(id: Long, action: PostAction, failure: ApiResult.Error, preview: Boolean) {
        when {
            failure.isGone -> {
                state.value = PostUiState(error = failure.toUiText())
                posts.announce(PostChange.Withdrawn(id))
                discussion.sync()
            }

            action != PostAction.Poll -> {
                state.update { it.copy(error = failure.toUiText(), failed = action) }

                if (preview) discussion.sync()
            }
        }
    }

    /** The heart changes on the tap; the server's answer sets the count, or the heart goes back with a notice. */
    private fun react(action: PostAction.React) {
        val page = state.value
        val before = page.post?.takeIf { page.open && !it.deleted && page.deleting.isEmpty() } ?: return

        if (before.id != action.post.id || before.reacted != action.post.reacted) return

        hearts.run(before.id, ImmediateGesture(
            show = {
                val after = before.withHeartToggled()
                state.update { it.hearted(before.id, after.reacted, after.reactionCount) }
            },
            undo = { _ ->
                val message = UiText.Resource(R.string.feed_like_failed_message)
                state.update { it.hearted(before.id, before.reacted, before.reactionCount, message) }
            },
            send = { posts.postReaction(before.id, before.reacted, action.reveal) },
        )) { answer -> state.update { it.hearted(before.id, answer.reacted, answer.reactionCount) } }
    }

    private suspend fun moderate(action: PostAction.Moderate): ApiResult<*> {
        val author = action.post.author.id

        return when (action.command) {
            PostModeration.Mute -> relationships.change(author, MemberCommand.Mute)
            PostModeration.Block -> relationships.change(author, MemberCommand.Block)
            PostModeration.Report -> posts.reportPost(action.post, action.reason ?: ReportReason.OTHER)
            PostModeration.Pin -> viewer.members.pin(action.post.id)
            PostModeration.Hide -> posts.hidePost(action.post, true).also { result ->
                if (result is ApiResult.Success) posts.hiddenFromPage.offer(action.post)
            }
            PostModeration.Delete -> posts.withdrawPost(action.post.id)
        }
    }

    private suspend fun <T> PostAction.applyResult(result: ApiResult<T>, change: PostUiState.(T) -> PostUiState) {
        if (!coroutineContext.isActive || state.value.removed != null) return

        when (result) {
            is ApiResult.Success -> state.update { it.change(result.data) }
            is ApiResult.Error -> state.update {
                it.copy(error = result.toUiText(), failed = takeUnless { result.isGone })
            }
        }
    }

    companion object {
        private val STAYING = setOf(PostModeration.Delete, PostModeration.Pin)

        val Factory = viewModelFactory {
            initializer {
                val graph = appContainer()
                graph.discussionStores.create(this) { composer ->
                    PostViewModel(graph.socialPublicationRepository, graph.postViewer,
                        graph.composer.discussion(composer, graph.notificationRepository))
                }
            }
        }
    }
}
