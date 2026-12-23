package com.novelrealm.mobile.feature.socialfeed.interaction

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.client.model.ReportReason
import com.novelrealm.client.model.SocialReplyResponse
import com.novelrealm.mobile.core.data.account.MemberCommand
import com.novelrealm.mobile.core.data.account.MemberRepository
import com.novelrealm.mobile.core.data.account.RelationshipRepository
import com.novelrealm.mobile.core.data.account.RestrictionChange
import com.novelrealm.mobile.core.data.account.UserRepository
import com.novelrealm.mobile.core.data.composer.DraftFolder
import com.novelrealm.mobile.core.data.publication.PostChange
import com.novelrealm.mobile.core.data.publication.SocialPublicationRepository
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.isGone
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.ui.noticequeue.DeferredCommits
import com.novelrealm.mobile.core.ui.noticequeue.ImmediateGesture
import com.novelrealm.mobile.core.ui.noticequeue.ImmediateGestures
import com.novelrealm.mobile.core.data.notification.NotificationRepository
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * A post and its replies. A heart answers at once and rolls back with a notice if the server refuses it. The deletion
 * of the post or of a reply waits for its « Annuler » to expire, and is sent when the page goes first. A reply that did
 * not leave stays in its field, whose button is the only way to send it again.
 */
class PostViewModel(private val posts: SocialPublicationRepository,
    private val relationships: RelationshipRepository, private val users: UserRepository? = null,
    drafts: DraftFolder? = null,
    private val notifications: NotificationRepository? = null,
    private val members: MemberRepository? = null) : ViewModel() {
    private val state = MutableStateFlow(PostUiState())
    val uiState: StateFlow<PostUiState> = state.asStateFlow()
    private val removals by lazy {
        DeferredCommits<Long>(viewModelScope) { pending -> state.update { it.copy(deleting = pending) } }
    }

    private val replyRemovals by lazy {
        DeferredCommits<IndexedValue<SocialReplyResponse>>(viewModelScope) { pending ->
            state.update { it.copy(removingReplies = pending) }
        }
    }

    private val written = PostReplyDraft(drafts, viewModelScope, posts)
    private val hearts = ImmediateGestures<Long>(viewModelScope)
    private val replies = ReplyPages(uiState, viewModelScope, posts) { change -> state.update(change) }
    private var read: Job? = null
    private val restrictedDuringRead = mutableListOf<RestrictionChange>()

    init {
        viewModelScope.launch {
            relationships.restrictionChanges.collect { change ->
                if (read?.isActive == true) restrictedDuringRead += change
                replies.restricted(change)
                state.update { it.afterRestrictions(listOf(change)) }
            }
        }

        viewModelScope.launch {
            posts.changes.filterIsInstance<PostChange.Removal>().collect { change ->
                state.update { it.afterRemoval(change) }
            }
        }
    }

    fun onAction(action: PostAction) {
        if (state.value.removed != null) return

        when (action) {
            is PostAction.Withdraw -> removals.stage(action.post.id,
                UiText.Resource(R.string.feed_post_deleted_message)) {
                val delete = PostAction.Moderate(action.post, PostModeration.Delete)

                delete.applyResult(posts.withdrawPost(delete.post.id)) { afterRemoval(it) }
            }
            is PostAction.ResolveWithdrawal -> removals.resolve(action.noticeId, action.undo)
            is PostAction.React -> react(action)
            // Nothing changes while the reply is on its way: the server receives what the member still reads.
            is PostAction.WriteReply -> state.value.post?.takeUnless { state.value.sendingReply }?.let { post ->
                state.update { it.copy(reply = action.text, replyError = null) }
                written.keep(post.id, action.text)
            }
            is PostAction.RemoveReply -> removeReply(action.reply)
            is PostAction.ReplyRemoval -> resolveReplyRemoval(action)
            PostAction.ClearError -> state.update { it.copy(error = null, failed = null) }
            PostAction.ClearNotice -> state.update { it.copy(notice = null) }
            is PostAction.Replies, is PostAction.Reach, PostAction.Reached -> replies.onAction(action)
            else -> submit(action)
        }
    }

    /** A safety action takes priority over a slow read. It never interrupts a write already sent. */
    private fun submit(action: PostAction) {
        if (state.value.busy) {
            if (action !is PostAction.Moderate && action !is PostAction.ReportReply) return

            read?.cancel() ?: return
        }

        val reads = action is PostAction.Read || action is PostAction.Refresh

        if (reads) replies.stop()

        restrictedDuringRead.clear()
        state.update {
            it.copy(busy = true, refreshing = action is PostAction.Refresh, sendingReply = action is PostAction.Reply,
                error = null, failed = null, replyError = it.replyError.takeUnless { action is PostAction.Reply })
        }

        val job = viewModelScope.launch {
            try {
                execute(action)
            } finally {
                if (isActive) state.update {
                    it.copy(busy = false, refreshing = false, sendingReply = false)
                }
            }
        }

        read = job.takeIf { reads }
    }

    private suspend fun execute(action: PostAction) {
        when (action) {
            is PostAction.Read -> {
                if (state.value.post?.id != action.id) written.resume(action.id) { text ->
                    state.update { it.copy(reply = text) }
                }

                action.applyResult(posts.socialPost(action.id, action.reveal)) { post ->
                    copy(post = excludingPendingReplies(post), revealed = action.reveal,
                        revealedContent = post.content.takeIf { action.reveal }).afterRestrictions(restrictedDuringRead)
                }

                if (state.value.post?.id == action.id) viewModelScope.launch {
                    notifications?.readTarget("POST", action.id)
                }

                viewModelScope.launch { loadMe() }
            }
            else -> write(action)
        }
    }

    private suspend fun write(action: PostAction) {
        when (action) {
            is PostAction.Refresh -> {
                execute(PostAction.Read(action.id, action.reveal))
                // Trying again reads the newest replies too, not the post alone.
                state.update { it.copy(failed = action.takeIf { _ -> it.failed != null }) }

                if (state.value.repliesLoaded && state.value.error == null) {
                    action.applyResult(posts.postReplies(action.id, action.reveal, null)) { page ->
                        withNewest(page).afterRestrictions(restrictedDuringRead)
                    }
                }
            }
            is PostAction.Reply -> reply(action)
            is PostAction.Moderate -> action.applyResult(moderate(action)) {
                if (action.command in STAYING) this else copy(removed = action.command)
            }
            is PostAction.ReportReply -> {
                val result = posts.reportReply(action.postId, action.reason, action.reply)
                action.applyResult(result) { removing(action.reply) }

                if (result is ApiResult.Success) state.value.replyChange(action.reply.id)?.let(posts::announce)
            }
            else -> Unit
        }
    }

    /** The heart changes on the tap; the server's answer sets the count, or the heart goes back with a notice. */
    private fun react(action: PostAction.React) {
        val before = state.value.post ?: action.post

        if (before.deleted) return

        hearts.run(before.id, ImmediateGesture(
            show = {
                val count = (before.reactionCount + if (before.reacted) -1 else 1).coerceAtLeast(0)
                state.update { it.copy(post = before).hearted(!before.reacted, count) }
            },
            undo = { _ ->
                state.update { it.hearted(before.reacted, before.reactionCount)
                    .copy(notice = UiText.Resource(R.string.feed_like_failed_message)) }
            },
            send = { posts.postReaction(before.id, before.reacted, action.reveal) },
        )) { answer -> state.update { it.hearted(answer.reacted, answer.reactionCount) } }
    }

    private suspend fun loadMe() {
        if (state.value.me != null) return

        (users?.getMe() as? ApiResult.Success)?.let { me -> state.update { it.copy(me = me.data) } }
    }

    private suspend fun moderate(action: PostAction.Moderate): ApiResult<*> {
        val author = action.post.author.id

        return when (action.command) {
            PostModeration.Mute -> relationships.change(author, MemberCommand.Mute)
            PostModeration.Block -> relationships.change(author, MemberCommand.Block)
            PostModeration.Report -> posts.reportPost(action.post, action.reason ?: ReportReason.OTHER)
            PostModeration.Pin -> members?.pin(action.post.id) ?: ApiResult.Success(Unit)
            PostModeration.Hide -> posts.hidePost(action.post, true).also { result ->
                if (result is ApiResult.Success) posts.hiddenFromPage.offer(action.post)
            }
            PostModeration.Delete -> posts.withdrawPost(action.post.id)
        }
    }

    private suspend fun reply(action: PostAction.Reply) {
        when (val result = written.send(action)) {
            is ApiResult.Error -> state.update { it.copy(replyError = result.toUiText()) }
            is ApiResult.Success -> {
                action.applyResult(result) { row -> withConfirmedReply(row) }
                state.value.replyChange()?.let(posts::announce)
            }
        }
    }

    /** The reply leaves at once; the server removes it once its « Annuler » ends, or it comes back with the failure. */
    private fun removeReply(reply: SocialReplyResponse) {
        val index = state.value.replies.indexOfFirst { it.id == reply.id }
        val postId = state.value.post?.id

        if (index < 0 || postId == null) return

        val removed = IndexedValue(index, reply)
        replyRemovals.stage(removed, UiText.Resource(R.string.feed_reply_deleted_message)) {
            val result = posts.removeReply(postId, reply.id)

            when (result) {
                is ApiResult.Error -> state.update { it.restoring(removed).copy(notice = result.toUiText()) }
                is ApiResult.Success -> state.value.replyChange(reply.id)?.let(posts::announce)
            }
        }

        state.update { it.removing(reply) }
    }

    /** « Annuler » puts the reply back where it was. */
    private fun resolveReplyRemoval(action: PostAction.ReplyRemoval) {
        val removed = state.value.removingReplies.firstOrNull { it.notice.id == action.noticeId }?.key

        if (replyRemovals.resolve(action.noticeId, action.undo) && action.undo && removed != null) {
            state.update { it.restoring(removed) }
        }
    }

    private suspend fun <T> PostAction.applyResult(result: ApiResult<T>, change: PostUiState.(T) -> PostUiState) {
        if (!currentCoroutineContext().isActive || state.value.removed != null) return

        when (result) {
            is ApiResult.Success -> state.update { it.change(result.data) }
            is ApiResult.Error -> state.update {
                it.copy(error = result.toUiText(), failed = takeUnless { result.isGone })
            }
        }
    }

    companion object {
        /** What leaves the page open: a deletion closes it by the change it announces. */
        private val STAYING = setOf(PostModeration.Delete, PostModeration.Pin)

        val Factory = viewModelFactory {
            initializer {
                val graph = appContainer()
                PostViewModel(graph.socialPublicationRepository, graph.relationshipRepository,
                    graph.userRepository, graph.composer.localDrafts.open(),
                    graph.notificationRepository, graph.memberRepository)
            }
        }
    }
}
