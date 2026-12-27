package com.novelrealm.mobile.feature.socialfeed.suggestions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.data.account.RelationshipRepository
import com.novelrealm.mobile.core.data.readersearch.SuggestionDeck
import com.novelrealm.mobile.core.data.readersearch.SuggestionSource
import com.novelrealm.mobile.core.ui.person.SuggestedReaders
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.flow.StateFlow

private const val CAROUSEL = 8

class SuggestedReadersViewModel(relationships: RelationshipRepository) : ViewModel() {
    private val deck = SuggestionDeck(SuggestionSource(CAROUSEL), relationships, viewModelScope)
    val uiState: StateFlow<SuggestedReaders> = deck.uiState

    fun onAction(action: SuggestedReadersAction) {
        when (action) {
            is SuggestedReadersAction.Follow -> deck.follow(action.memberId)
            is SuggestedReadersAction.Dismiss -> deck.dismiss(action.memberId)
            is SuggestedReadersAction.NoticeHandled -> deck.resolve(action.id)
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { SuggestedReadersViewModel(appContainer().relationshipRepository) }
        }
    }
}
