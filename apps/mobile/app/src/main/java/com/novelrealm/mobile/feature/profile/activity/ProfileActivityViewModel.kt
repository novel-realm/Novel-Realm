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
import com.novelrealm.mobile.core.network.map
import com.novelrealm.mobile.di.appContainer
import com.novelrealm.mobile.feature.profile.content.ProfileTabKey
import com.novelrealm.mobile.feature.profile.paging.ProfilePager
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What a member wrote about the novels they read, reviews and reading recaps; quotes have their own tab. */
class ProfileActivityViewModel(handle: SavedStateHandle, private val content: ProfileContentRepository) : ViewModel() {
    private val member = ProfileTabKey.from(handle)
    private val pager = ProfilePager(viewModelScope, SocialPostResponse::id) { cursor ->
        content.posts(member.memberId, KINDS, cursor, member.preview).map { ListSlice(it.items, it.nextCursor) }
    }

    val uiState: StateFlow<ProfileActivityUiState> = pager.page.map { ProfileActivityUiState(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, ProfileActivityUiState())

    init {
        pager.load(true)

        viewModelScope.launch { content.changes.collect(::follow) }
    }

    private fun follow(change: PostChange) {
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
            is ProfileActivityAction.Reveal -> pager.reveal(action.id) { content.revealPost(action.id) }
            is ProfileActivityAction.Open, is ProfileActivityAction.OpenNovel -> Unit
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
