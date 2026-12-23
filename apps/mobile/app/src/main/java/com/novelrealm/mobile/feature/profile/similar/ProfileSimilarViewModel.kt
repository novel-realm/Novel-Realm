package com.novelrealm.mobile.feature.profile.similar

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.data.account.RelationshipRepository
import com.novelrealm.mobile.core.data.readersearch.SuggestionDeck
import com.novelrealm.mobile.core.data.readersearch.SuggestionSource
import com.novelrealm.mobile.core.ui.person.SuggestedReaders
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.flow.StateFlow

private const val MEMBER = "memberId"
private const val SHOWN = 12

/** The readers close to a profile just followed, which its carousel offers to follow too. */
class ProfileSimilarViewModel(handle: SavedStateHandle, relationships: RelationshipRepository) : ViewModel() {
    private val deck = SuggestionDeck(SuggestionSource(SHOWN, checkNotNull(handle.get<Long>(MEMBER))), relationships,
        viewModelScope)
    val uiState: StateFlow<SuggestedReaders> = deck.uiState

    fun onAction(action: ProfileSimilarAction) {
        when (action) {
            is ProfileSimilarAction.Follow -> deck.follow(action.memberId)
            is ProfileSimilarAction.NoticeHandled -> deck.resolve(action.id)
            is ProfileSimilarAction.Dismiss -> deck.dismiss(action.memberId)
        }
    }

    companion object {
        internal fun factory(memberId: Long) = viewModelFactory {
            initializer {
                val handle = createSavedStateHandle().apply { set(MEMBER, memberId) }
                ProfileSimilarViewModel(handle, appContainer().relationshipRepository)
            }
        }
    }
}
