package com.novelrealm.mobile.feature.reader.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.client.model.SocialPreferencesRequest
import com.novelrealm.client.model.SpoilerMode
import com.novelrealm.mobile.core.data.account.MemberRepository
import com.novelrealm.mobile.core.preference.settings.BasePreferences
import com.novelrealm.mobile.core.preference.reader.ReaderPreferences
import com.novelrealm.mobile.core.preference.reader.ReaderSettings
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val STOP_TIMEOUT_MILLIS = 5_000L

/**
 * The reading comfort settings of Profile › Reading. The reader tunes the same ones from its own sheet: both go through
 * the same preferences, so the two screens agree without effort, and the sync carries the change like any other
 * synced preference. The spoiler setting lives with the member's social preferences, which the server's gate reads,
 * so that the web and the app agree.
 */
class ReaderSettingsViewModel(
    private val preferences: ReaderPreferences,
    private val members: MemberRepository,
    private val base: BasePreferences,
) : ViewModel() {

    private var sequence = 0L
    private val reset = MutableStateFlow<Pair<Long, ReaderSettings>?>(null)
    private val spoilers = MutableStateFlow(SpoilerSetting())
    private var attempt: () -> Unit = ::readSpoilers

    val uiState: StateFlow<ReaderSettingsUiState> =
        combine(preferences.settingsChanges(), reset, spoilers, base.incognitoMode.changes()) {
            settings, previous, spoiler, privateReading ->
            val resetId = previous?.first?.takeIf { settings == ReaderSettings.DEFAULT }

            ReaderSettingsUiState(settings, resetId, spoiler.mode, spoiler.error, privateReading)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = ReaderSettingsUiState(preferences.settings(), privateReading = base.incognitoMode.get()),
        )

    init {
        readSpoilers()
    }

    fun onAction(action: ReaderSettingsAction) {
        when (action) {
            is ReaderSettingsAction.Update -> {
                reset.value = null
                preferences.update(action.transform)
            }
            ReaderSettingsAction.Reset -> {
                val previous = preferences.settings()

                if (previous != ReaderSettings.DEFAULT) {
                    reset.value = ++sequence to previous
                    preferences.set(ReaderSettings.DEFAULT)
                }
            }
            is ReaderSettingsAction.ResolveReset -> resolve(action)
            is ReaderSettingsAction.Spoilers -> chooseSpoilers(action.mode)
            ReaderSettingsAction.RetrySpoilers -> attempt()
            is ReaderSettingsAction.PrivateReading -> base.incognitoMode.set(action.enabled)
            ReaderSettingsAction.Back -> Unit
        }
    }

    private fun readSpoilers() {
        attempt = ::readSpoilers
        viewModelScope.launch {
            spoilers.value = when (val result = members.preferences()) {
                is ApiResult.Error -> SpoilerSetting(error = result)
                is ApiResult.Success -> SpoilerSetting(result.data.spoilers)
            }
        }
    }

    /** Shows the choice at once, and the previous one back, with the reason, if the server refuses it. */
    private fun chooseSpoilers(mode: SpoilerMode) {
        val previous = spoilers.value.mode ?: return

        attempt = { chooseSpoilers(mode) }
        spoilers.value = SpoilerSetting(mode)
        viewModelScope.launch {
            val result = members.updatePreferences(SocialPreferencesRequest(spoilers = mode))

            if (result is ApiResult.Error && spoilers.value.mode == mode) {
                spoilers.value = SpoilerSetting(previous, result)
            }
        }
    }

    private fun resolve(action: ReaderSettingsAction.ResolveReset) {
        val entry = reset.value ?: return

        if (entry.first != action.id) return

        reset.value = null

        if (action.undo && preferences.settings() == ReaderSettings.DEFAULT) preferences.set(entry.second)
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = appContainer()
                ReaderSettingsViewModel(container.readerPreferences, container.memberRepository,
                    container.basePreferences)
            }
        }
    }
}

/** The account's spoiler setting as last known, and why the server did not tell it or refused the last choice. */
private data class SpoilerSetting(val mode: SpoilerMode? = null, val error: ApiResult.Error? = null)
