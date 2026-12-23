package com.novelrealm.mobile.feature.socialfeed.hidden

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.data.publication.SocialPublicationRepository
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeResult
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.isGone
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** « Annuler » after « Masquer » on the page of a post, which closed: it outlives that page, as the root does. */
internal class HiddenPostsViewModel(private val posts: SocialPublicationRepository) : ViewModel() {
    private val state = MutableStateFlow(HiddenPostsUiState())
    val uiState: StateFlow<HiddenPostsUiState> = state.asStateFlow()
    private var failures = 0

    init {
        viewModelScope.launch {
            posts.hiddenFromPage.entries.collect { hidden -> state.update { it.copy(hidden = hidden) } }
        }
    }

    fun onAction(action: HiddenPostsAction) {
        when (action) {
            is HiddenPostsAction.NoticeEnded -> {
                val post = state.value.postOf(action.id) ?: return

                posts.hiddenFromPage.settle(post)
                state.update { current -> current.copy(failed = current.failed.filterNot { it.post.id == post.id }) }

                if (action.result == NrNoticeResult.Performed) bringBack(post)
            }
        }
    }

    private fun bringBack(post: SocialPostResponse) {
        viewModelScope.launch {
            val result = posts.hidePost(post, false)

            if (result is ApiResult.Error) {
                val failure = FailedReturn(post, ++failures, result.toUiText(), retriable = !result.isGone)
                state.update { it.copy(failed = it.failed + failure) }
            }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { HiddenPostsViewModel(appContainer().socialPublicationRepository) }
        }
    }
}
