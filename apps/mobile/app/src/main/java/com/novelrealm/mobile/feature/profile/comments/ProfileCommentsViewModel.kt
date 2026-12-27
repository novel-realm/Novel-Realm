package com.novelrealm.mobile.feature.profile.comments

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.client.model.MemberCommentKind
import com.novelrealm.client.model.MemberCommentResponse
import com.novelrealm.mobile.core.data.paging.ListSlice
import com.novelrealm.mobile.core.data.discussion.CommentRepository
import com.novelrealm.mobile.core.data.passage.PassageRepository
import com.novelrealm.mobile.core.data.profile.ProfileContentRepository
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.map
import com.novelrealm.mobile.core.ui.discussion.COMMENT_REMOVED
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.core.ui.noticequeue.DeferredCommits
import com.novelrealm.mobile.di.appContainer
import com.novelrealm.mobile.feature.profile.content.ProfileTabKey
import com.novelrealm.mobile.feature.profile.paging.ProfilePager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/**
 * The comments of a member, under chapters and on passages, as their profile lists them. A comment past the viewer's
 * progress arrives without its text and opens on demand. The owner deletes one by the route of its kind, after a moment
 * to undo it; leaving the profile sooner sends the deletion then.
 */
class ProfileCommentsViewModel(
    handle: SavedStateHandle,
    private val content: ProfileContentRepository,
    private val chapterComments: CommentRepository,
    private val passageComments: PassageRepository,
) : ViewModel() {
    private val member = ProfileTabKey.from(handle)
    private val pager = ProfilePager(viewModelScope, { comment: MemberCommentResponse -> comment.rowId }) { cursor ->
        content.comments(member.memberId, member.preview, cursor).map { ListSlice(it.items, it.nextCursor) }
    }

    private val local = MutableStateFlow(ProfileCommentsUiState(owner = member.owner))
    private val removals = DeferredCommits<MemberCommentResponse>(viewModelScope) { pending ->
        local.update { it.copy(removals = pending) }
    }

    val uiState: StateFlow<ProfileCommentsUiState> =
        combine(local, pager.page) { state, page -> state.copy(page = page) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, local.value)

    init {
        pager.load(true)
    }

    fun onAction(action: ProfileCommentsAction) {
        when (action) {
            is ProfileCommentsAction.Load -> pager.load(action.first)
            ProfileCommentsAction.Returned -> pager.refresh()
            is ProfileCommentsAction.Reveal -> reveal(action.comment)
            is ProfileCommentsAction.Delete -> stageRemoval(action.comment)
            is ProfileCommentsAction.Resolve -> removals.resolve(action.noticeId, action.undo)
            ProfileCommentsAction.MessageShown -> local.update { it.copy(message = null) }
            is ProfileCommentsAction.Open, is ProfileCommentsAction.OpenNovel,
            is ProfileCommentsAction.OpenMember -> Unit
        }
    }

    private fun stageRemoval(comment: MemberCommentResponse) {
        if (!member.owner) return

        removals.stage(comment, COMMENT_REMOVED) { delete(comment) }
    }

    private fun reveal(comment: MemberCommentResponse) {
        pager.reveal(comment.rowId, MemberCommentResponse::withRevealedContent) {
            content.revealComment(member.memberId, comment.kind, comment.id)
        }
    }

    private suspend fun delete(comment: MemberCommentResponse) {
        val result = if (comment.kind == MemberCommentKind.PASSAGE) passageComments.delete(comment.id)
            else chapterComments.delete(comment.id)

        when (result) {
            is ApiResult.Success -> {
                pager.change { items -> items.filterNot { it.rowId == comment.rowId } }

                if (comment.reply) pager.refresh()
            }
            is ApiResult.Error -> local.update { it.copy(message = result.toUiText()) }
        }
    }

    companion object {
        internal fun factory(member: ProfileTabKey) = viewModelFactory {
            initializer {
                val container = appContainer()
                ProfileCommentsViewModel(member.savedIn(createSavedStateHandle()), container.profileContentRepository,
                    container.commentRepository, container.passageRepository)
            }
        }
    }
}
