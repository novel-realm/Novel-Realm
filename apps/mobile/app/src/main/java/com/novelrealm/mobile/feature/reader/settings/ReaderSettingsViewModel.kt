package com.novelrealm.mobile.feature.reader.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.client.model.SocialPreferencesRequest
import com.novelrealm.client.model.SpoilerMode
import com.novelrealm.mobile.core.data.account.MemberRepository
import com.novelrealm.mobile.core.preference.reader.ReaderPreferences
import com.novelrealm.mobile.core.preference.reader.ReaderSettingsEditor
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
 * The display settings follow the reader. The account keeps the spoiler setting for both clients.
 */
class ReaderSettingsViewModel(
    preferences: ReaderPreferences,
    private val members: MemberRepository,
) : ViewModel() {

    private val editor = ReaderSettingsEditor(preferences)
    private val spoilers = MutableStateFlow(SpoilerSetting())
    private var attempt: () -> Unit = ::readSpoilers

    val uiState: StateFlow<ReaderSettingsUiState> =
        combine(editor.changes, spoilers) { (settings, resetId), spoiler ->
            ReaderSettingsUiState(settings, resetId, spoiler.mode, spoiler.error)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = ReaderSettingsUiState(preferences.settings()),
        )

    init {
        readSpoilers()
    }

    fun onAction(action: ReaderSettingsAction) {
        when (action) {
            is ReaderSettingsAction.Update -> editor.update(action.transform)
            ReaderSettingsAction.Reset -> editor.reset()
            is ReaderSettingsAction.ResolveReset -> editor.resolve(action.id, action.undo)
            is ReaderSettingsAction.Spoilers -> chooseSpoilers(action.mode)
            ReaderSettingsAction.RetrySpoilers -> attempt()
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

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = appContainer()
                ReaderSettingsViewModel(container.readerPreferences, container.memberRepository)
            }
        }
    }
}

/** The account's spoiler setting as last known, and why the server did not tell it or refused the last choice. */
private data class SpoilerSetting(val mode: SpoilerMode? = null, val error: ApiResult.Error? = null)
