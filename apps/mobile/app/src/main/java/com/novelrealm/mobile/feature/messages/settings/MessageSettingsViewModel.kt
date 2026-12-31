package com.novelrealm.mobile.feature.messages.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.client.model.MessagingSettingsRequest
import com.novelrealm.client.model.MessagingSettingsResponse
import com.novelrealm.mobile.core.data.messages.MessagingSettingsRepository
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.di.appContainer
import com.novelrealm.mobile.feature.messages.chrome.wording
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class MessageSettingsUiState(val settings: MessagingSettingsResponse? = null,
    val busy: Boolean = true, val error: UiText? = null)

internal sealed interface MessageSettingsAction {
    /** Reads the settings again; a change the server refused is given up. */
    data object Load : MessageSettingsAction
    data object Retry : MessageSettingsAction
    data class Change(val patch: MessagingSettingsRequest) : MessageSettingsAction
}

internal class MessageSettingsViewModel(private val repository: MessagingSettingsRepository) : ViewModel() {
    private val state = MutableStateFlow(MessageSettingsUiState())
    val uiState: StateFlow<MessageSettingsUiState> = state

    /** The change the server refused, which a retry sends again; null when it is the reading that failed. */
    private var refused: MessagingSettingsRequest? = null

    init { load(null) }

    fun onAction(action: MessageSettingsAction) {
        if (state.value.busy) return

        when (action) {
            MessageSettingsAction.Load -> load(null)
            MessageSettingsAction.Retry -> load(refused)
            is MessageSettingsAction.Change -> load(action.patch)
        }
    }

    private fun load(patch: MessagingSettingsRequest?) {
        refused = null
        state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            when (val result = if (patch == null) repository.get() else repository.update(patch)) {
                is ApiResult.Success -> state.value = MessageSettingsUiState(result.data, busy = false)
                is ApiResult.Error -> {
                    refused = patch
                    state.update { it.copy(busy = false, error = result.wording()) }
                }
            }
        }
    }

    companion object {
        val Factory = viewModelFactory { initializer { MessageSettingsViewModel(appContainer()
            .messagingSettingsRepository) } }
    }
}
