package com.novelrealm.mobile.feature.profile.activity

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.client.model.SocialPostKind
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.data.paging.ListSlice
import com.novelrealm.mobile.core.data.profile.ProfileContentRepository
import com.novelrealm.mobile.core.data.publication.PostChange
import com.novelrealm.mobile.core.data.publication.after
import com.novelrealm.mobile.core.data.publication.withRevealedContent
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.map
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.core.ui.noticequeue.DeferredCommits
import com.novelrealm.mobile.core.ui.noticequeue.keys
import com.novelrealm.mobile.di.appContainer
import com.novelrealm.mobile.feature.profile.content.ProfileTabKey
import com.novelrealm.mobile.feature.profile.paging.ProfilePager
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What a member wrote about the novels they read, reviews and reading recaps; quotes have their own tab. */
class ProfileActivityViewModel(handle: SavedStateHandle, private val content: ProfileContentRepository) : ViewModel() {
    private val member = ProfileTabKey.from(handle)
    private val pager = ProfilePager(viewModelScope, SocialPostResponse::id) { cursor ->
        content.posts(member.memberId, KINDS, cursor, member.preview).map { ListSlice(it.items, it.nextCursor) }
    }

    private val local = MutableStateFlow(ProfileActivityUiState())
    private val removals = DeferredCommits<Long>(viewModelScope) { pending ->
        local.update { it.copy(removals = pending) }
    }

    val uiState: StateFlow<ProfileActivityUiState> = combine(local, pager.page) { state, page ->
        val hidden = state.removals.keys()

        state.copy(page = if (hidden.isEmpty()) page else page.copy(items = page.items.filterNot { it.id in hidden }))
    }.stateIn(viewModelScope, SharingStarted.Eagerly, local.value)

    init {
        pager.load(true)

        viewModelScope.launch { content.changes.collect(::follow) }
    }

    private fun follow(change: PostChange) {
        if (member.preview && change.isAuthorUpdate) return

        when (change) {
            is PostChange.Visibility -> if (!member.owner && change.authorId == member.memberId &&
                change.kind in KINDS) pager.visibility(change.id, change.hidden)
            is PostChange.Published -> if (change.post.author.id == member.memberId && change.post.kind in KINDS) {
                pager.change { items -> (listOf(change.post) + items).distinctBy { it.id } }
            }
            else -> pager.change { items -> items.after(change).filterNot { it.deleted } }
        }

        // A quote's remaining caption joins Activity for the first time once its card leaves the grid.
        if (member.owner && change is PostChange.Detached && change.kind == SocialPostKind.QUOTE) pager.refresh()
    }

    fun onAction(action: ProfileActivityAction) {
        when (action) {
            is ProfileActivityAction.Load -> pager.load(action.first)
            ProfileActivityAction.Returned -> pager.refresh()
            is ProfileActivityAction.Reveal -> pager.reveal(action.id, SocialPostResponse::withRevealedContent) {
                content.revealPost(action.id)
            }
            is ProfileActivityAction.Delete -> withdraw(action.post)
            is ProfileActivityAction.Resolve -> removals.resolve(action.id, action.undo)
            ProfileActivityAction.MessageShown -> local.update { it.copy(message = null) }
            is ProfileActivityAction.Open, is ProfileActivityAction.OpenNovel, is ProfileActivityAction.Edit,
            is ProfileActivityAction.OpenMember -> Unit
        }
    }

    private fun withdraw(post: SocialPostResponse) {
        if (!member.owner || member.preview || !post.mine) return

        if (post.deleted) return

        removals.stage(post.id, UiText.Resource(R.string.feed_post_deleted_message)) {
            val result = content.withdraw(post.id)

            if (result is ApiResult.Error) local.update { it.copy(message = result.toUiText()) }
        }
    }

    companion object {
        private val KINDS = listOf(SocialPostKind.REVIEW, SocialPostKind.NOTE)

        internal fun factory(member: ProfileTabKey) = viewModelFactory {
            initializer {
                ProfileActivityViewModel(member.savedIn(createSavedStateHandle()),
                    appContainer().profileContentRepository)
            }
        }
    }
}

private val PostChange.isAuthorUpdate: Boolean get() = this is PostChange.Edited || this is PostChange.Published
