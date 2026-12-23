package com.novelrealm.mobile.feature.reader.quote.creation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.data.anchor.AnchorRepository
import com.novelrealm.mobile.core.data.passage.QuoteRepository
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.core.ui.noticequeue.ImmediateGesture
import com.novelrealm.mobile.core.ui.noticequeue.ImmediateGestures
import com.novelrealm.mobile.feature.reader.quote.selection.toRequest
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal fun quotesKey(chapterId: Long): String = "quotes-$chapterId"

/**
 * Creates a quote from the reader. Kept apart from the comments of the chapter: quoting is private and commenting
 * public, and one state for both would make each know the rules of the other, hence its own ViewModel rather than the
 * passage's. The quote carries the anchor of its passage, from the paragraphs the reader hashed for the chapter.
 */
class ChapterQuoteViewModel(
    private val chapterId: Long,
    private val quoteRepository: QuoteRepository,
    private val anchorRepository: AnchorRepository,
) : ViewModel() {

    private val mutableUiState = MutableStateFlow(ChapterQuoteUiState())
    val uiState: StateFlow<ChapterQuoteUiState> = mutableUiState.asStateFlow()

    private val marks = ImmediateGestures<Long>(viewModelScope)

    fun onAction(action: ChapterQuoteAction) {
        when (action) {
            is ChapterQuoteAction.Select -> mutableUiState.update { it.copy(selection = action.range, error = null) }
            ChapterQuoteAction.Cancel -> mutableUiState.update { it.copy(selection = null, error = null) }
            ChapterQuoteAction.ConfirmationShown -> mutableUiState.update {
                it.copy(confirmation = null, savedQuote = null, markError = null)
            }
            ChapterQuoteAction.Save -> save()
            ChapterQuoteAction.ToggleSpoiler -> toggleSpoiler()
        }
    }

    /**
     * Shows the new mark at once, and the old one back with the reason if the server refuses it, even once the
     * confirmation of the quote ended: a refusal may come long after.
     */
    private fun toggleSpoiler() {
        val quote = mutableUiState.value.savedQuote ?: return
        val marked = quote.copy(spoiler = !quote.spoiler)

        marks.run(quote.id, ImmediateGesture(
            show = { mutableUiState.update { it.confirming(marked) } },
            undo = { refusal -> mutableUiState.update { it.confirming(quote, refusal.toUiText()) } },
            send = { quoteRepository.markSpoiler(quote.id, marked.spoiler) },
        ))
    }

    private fun save() {
        val current = mutableUiState.value
        val range = current.selection ?: return

        if (current.isSaving) return

        val request = range.toRequest(anchorRepository.cached(chapterId))

        mutableUiState.update { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            val result = quoteRepository.create(chapterId, request)
            mutableUiState.update { state ->
                when (result) {
                    is ApiResult.Success -> state.confirming(result.data).copy(
                        isSaving = false,
                        selection = state.selection.takeUnless { it === range },
                    )
                    is ApiResult.Error -> state.copy(
                        isSaving = false,
                        error = result.toUiText().takeIf { state.selection === range },
                    )
                }
            }
        }
    }

    companion object {
        fun factory(chapterId: Long): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = appContainer()
                ChapterQuoteViewModel(chapterId, container.quoteRepository, container.anchorRepository)
            }
        }
    }
}
