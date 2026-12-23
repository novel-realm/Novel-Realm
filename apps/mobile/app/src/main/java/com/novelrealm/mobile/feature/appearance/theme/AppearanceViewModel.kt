package com.novelrealm.mobile.feature.appearance.theme

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.preference.settings.UiPreferences
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

private const val STOP_TIMEOUT_MILLIS = 5_000L

/** The theme and its mode: the root theme observes the same preferences, so a choice applies at once. */
class AppearanceViewModel(private val preferences: UiPreferences) : ViewModel() {

    val uiState: StateFlow<AppearanceUiState> =
        combine(preferences.appearanceChanges(), preferences.dateFormat.changes()) { appearance, format ->
            appearance.toAppearanceUiState(format)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = preferences.appearance().toAppearanceUiState(preferences.dateFormat.get()),
        )

    fun onAction(action: AppearanceAction) {
        when (action) {
            is AppearanceAction.SelectThemeMode -> preferences.themeMode.set(action.mode)
            is AppearanceAction.SelectDateFormat -> preferences.dateFormat.set(action.format)
            is AppearanceAction.SelectAppTheme -> preferences.appTheme.set(action.theme)
            is AppearanceAction.SetPureBlack -> preferences.themeDarkAmoled.set(action.enabled)
            // The screen handles it.
            AppearanceAction.Back -> Unit
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { AppearanceViewModel(appContainer().uiPreferences) }
        }
    }
}
