package com.novelrealm.mobile.app.notice

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.data.card.store.session.CardLibrary
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

internal sealed interface CardProblemsAction {
    data class Dismiss(val id: String) : CardProblemsAction
}

internal class CardProblemsViewModel(private val cards: CardLibrary) : ViewModel() {
    val uiState: StateFlow<NrNotice?> = cards.pending.map { problem ->
        problem?.let { NrNotice(it.id, ApiResult.Error(it.code, "", reason = it.reason).toUiText()) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    fun onAction(action: CardProblemsAction) {
        when (action) {
            is CardProblemsAction.Dismiss -> viewModelScope.launch { cards.current.problems.dismiss(action.id) }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { CardProblemsViewModel(appContainer().cards) }
        }
    }
}
