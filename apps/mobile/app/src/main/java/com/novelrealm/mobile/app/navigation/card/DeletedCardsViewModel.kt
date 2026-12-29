package com.novelrealm.mobile.app.navigation.card

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.data.passage.QuoteRepository
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Keeps the quotes deleted while no screen listens, during a rotation for one, until the back stack closed them. */
internal class DeletedCardsViewModel(quoteRepository: QuoteRepository) : ViewModel() {
    private val state = MutableStateFlow(DeletedCardsUiState())
    val uiState: StateFlow<DeletedCardsUiState> = state.asStateFlow()

    init {
        viewModelScope.launch {
            quoteRepository.changed.filter { it.deleted }.collect { deletion ->
                state.update { it.copy(quotes = it.quotes + deletion.id) }
            }
        }
    }

    fun onAction(action: DeletedCardsAction) {
        when (action) {
            is DeletedCardsAction.Closed -> state.update { it.copy(quotes = it.quotes - action.quotes) }
        }
    }

    companion object {
        val Factory = viewModelFactory { initializer { DeletedCardsViewModel(appContainer().quoteRepository) } }
    }
}
