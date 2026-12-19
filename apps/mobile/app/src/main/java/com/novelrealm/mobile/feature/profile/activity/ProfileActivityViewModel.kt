package com.novelrealm.mobile.feature.profile.activity

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.client.model.SocialPostKind
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.data.profile.ProfileContentRepository
import com.novelrealm.mobile.core.data.publication.PostChange
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.di.appContainer
import com.novelrealm.mobile.feature.profile.content.ProfileTabKey
import com.novelrealm.mobile.feature.profile.paging.ProfilePager
import com.novelrealm.mobile.feature.profile.paging.ProfileSlice
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What a member wrote about the novels they read, reviews and reading recaps; quotes have their own tab. */
class ProfileActivityViewModel(handle: SavedStateHandle, private val content: ProfileContentRepository) : ViewModel() {
    private val member = ProfileTabKey.from(handle)
    private val pager = ProfilePager(viewModelScope, SocialPostResponse::id) { cursor ->
        when (val result = content.posts(member.memberId, KINDS, cursor)) {
            is ApiResult.Error -> result
            is ApiResult.Success -> ApiResult.Success(ProfileSlice(result.data.items, result.data.nextCursor))
        }
    }

    val uiState: StateFlow<ProfileActivityUiState> = pager.page.map { ProfileActivityUiState(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, ProfileActivityUiState())

    init {
        pager.load(true)

        if (!member.owner) viewModelScope.launch {
            content.visibility.collect { change ->
                if (change.authorId == member.memberId && change.kind in KINDS) {
                    pager.visibility(change.id, change.hidden)
                }
            }
        }

        viewModelScope.launch {
            content.removals.collect { change ->
                afterRemoval(change)
            }
        }
    }

    private fun afterRemoval(change: PostChange.Removal) {
        pager.change { items ->
            items.mapNotNull { post ->
                if (change.matches(post)) change.remaining(post)?.takeUnless { it.deleted } else post
            }
        }

        // A quote's remaining caption joins Activity for the first time once its card leaves the grid.
        if (member.owner && change is PostChange.Detached && change.kind == SocialPostKind.QUOTE) pager.refresh()
    }

    fun onAction(action: ProfileActivityAction) {
        when (action) {
            is ProfileActivityAction.Load -> pager.load(action.first)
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
