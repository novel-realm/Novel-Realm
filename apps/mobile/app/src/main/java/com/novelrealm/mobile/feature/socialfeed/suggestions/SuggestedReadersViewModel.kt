package com.novelrealm.mobile.feature.socialfeed.suggestions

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

private const val LIMIT = "limit"

/** The readers the Fil suggests, under an empty « Abonnements » or as the carousel of « Communauté ». */
class SuggestedReadersViewModel(handle: SavedStateHandle, relationships: RelationshipRepository) : ViewModel() {
    private val deck = SuggestionDeck(SuggestionSource(handle[LIMIT] ?: 0), relationships, viewModelScope)
    val uiState: StateFlow<SuggestedReaders> = deck.uiState

    fun onAction(action: SuggestedReadersAction) {
        when (action) {
            is SuggestedReadersAction.Follow -> deck.follow(action.memberId)
            is SuggestedReadersAction.Dismiss -> deck.dismiss(action.memberId)
            is SuggestedReadersAction.NoticeHandled -> deck.resolve(action.id)
        }
    }

    companion object {
        internal fun factory(limit: Int) = viewModelFactory {
            initializer {
                val handle = createSavedStateHandle().apply { set(LIMIT, limit) }
                SuggestedReadersViewModel(handle, appContainer().relationshipRepository)
            }
        }
    }
}
