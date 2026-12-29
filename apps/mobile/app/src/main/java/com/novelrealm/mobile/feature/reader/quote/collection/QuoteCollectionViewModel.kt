package com.novelrealm.mobile.feature.reader.quote.collection

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.data.communitybook.quotedChapter
import com.novelrealm.mobile.core.data.passage.QuoteRepository
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Finds the chapter of a quote the member picks in the drawer of all of theirs. */
class QuoteCollectionViewModel(private val quoteRepository: QuoteRepository) : ViewModel() {

    private val state = MutableStateFlow(QuoteCollectionUiState())
    private var lookup: Job? = null
    val uiState: StateFlow<QuoteCollectionUiState> = state.asStateFlow()

    fun onAction(action: QuoteCollectionAction) {
        when (action) {
            is QuoteCollectionAction.Locate -> locate(action.quoteId)
            QuoteCollectionAction.Cancel -> {
                lookup?.cancel()
                state.value = QuoteCollectionUiState()
            }

            QuoteCollectionAction.ChapterOpened -> state.update { it.copy(chapter = null) }
            QuoteCollectionAction.FailureShown -> state.update { it.copy(failure = null) }
        }
    }

    private fun locate(quoteId: Long) {
        lookup?.cancel()
        state.value = QuoteCollectionUiState(locating = true)

        lookup = viewModelScope.launch {
            val anchor = quoteRepository.anchor(quoteId)
            ensureActive()

            state.value = when (anchor) {
                is ApiResult.Success -> QuoteCollectionUiState(chapter = anchor.data.quotedChapter(quoteId))
                is ApiResult.Error -> QuoteCollectionUiState(failure = anchor.toUiText())
            }
        }
    }

    companion object {
        val Factory = viewModelFactory { initializer { QuoteCollectionViewModel(appContainer().quoteRepository) } }
    }
}
