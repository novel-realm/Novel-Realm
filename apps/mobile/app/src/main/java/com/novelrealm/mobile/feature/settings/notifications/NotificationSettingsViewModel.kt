package com.novelrealm.mobile.feature.settings.notifications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.preference.library.LibraryPreferences
import com.novelrealm.mobile.di.appContainer
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

internal data class NotificationSettingsUiState(val hideLibraryTitles: Boolean = false)

internal sealed interface NotificationSettingsAction {
    data class HideLibraryTitles(val hide: Boolean) : NotificationSettingsAction
}

internal class NotificationSettingsViewModel(library: LibraryPreferences) : ViewModel() {
    private val hideTitles = library.hideLibraryNotificationTitles

    val uiState: StateFlow<NotificationSettingsUiState> = hideTitles.changes().map(::NotificationSettingsUiState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5.seconds),
            NotificationSettingsUiState(hideTitles.get()))

    fun onAction(action: NotificationSettingsAction) {
        when (action) {
            is NotificationSettingsAction.HideLibraryTitles -> hideTitles.set(action.hide)
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { NotificationSettingsViewModel(appContainer().libraryPreferences) }
        }
    }
}
