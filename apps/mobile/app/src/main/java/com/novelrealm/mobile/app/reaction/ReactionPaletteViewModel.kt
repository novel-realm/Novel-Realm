package com.novelrealm.mobile.feature.messages.reaction

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.data.emoji.EmojiSearchResult
import com.novelrealm.mobile.core.data.emoji.ReactionPaletteRepository
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val STOP_TIMEOUT_MILLIS = 5_000L

/** The emoji of the reader's reactions to the messages of a conversation. */
class ReactionPaletteViewModel(private val palette: ReactionPaletteRepository) : ViewModel() {

    private val search = MutableStateFlow(EmojiSearchResult())

    /** The search still running: a new query cancels it, so that a slower earlier answer never shows last. */
    private var searching: Job? = null

    val uiState: StateFlow<ReactionPaletteUiState> = combine(palette.palette, search, ::ReactionPaletteUiState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), ReactionPaletteUiState())

    init {
        viewModelScope.launch { palette.sync() }
    }

    fun onAction(action: ReactionPaletteAction) {
        when (action) {
            is ReactionPaletteAction.Use -> viewModelScope.launch { palette.record(action.emoji) }
            is ReactionPaletteAction.ChooseTone -> palette.chooseTone(action.base, action.variant)
            is ReactionPaletteAction.Search -> {
                searching?.cancel()
                searching = viewModelScope.launch { search.value = palette.search(action.query) }
            }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { ReactionPaletteViewModel(appContainer().reactionPaletteRepository) }
        }
    }
}
