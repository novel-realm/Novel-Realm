package com.novelrealm.mobile.feature.explore.sourcesettings

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.data.source.setting.ConfigurableSource
import com.novelrealm.mobile.core.data.source.setting.SourceSetting
import com.novelrealm.mobile.core.data.source.sources.SourceListRepository
import com.novelrealm.mobile.core.ui.backstack.toRoute
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The settings of a source of an extension, each kept as soon as the member changes it. */
class SourceSettingsViewModel(
    saved: SavedStateHandle,
    private val sourceListRepository: SourceListRepository,
) : ViewModel() {
    private val sourceId = saved.toRoute<SourceSettingsRoute>().sourceId
    private val state = MutableStateFlow(SourceSettingsUiState())
    private val writes = Mutex()
    private var source: ConfigurableSource? = null

    val uiState: StateFlow<SourceSettingsUiState> = state.asStateFlow()

    init {
        viewModelScope.launch {
            val found = sourceListRepository.configurable(sourceId)

            source = found
            state.value = SourceSettingsUiState(isLoading = false, found?.name.orEmpty(), found?.settings().orEmpty())
        }
    }

    fun onAction(action: SourceSettingsAction) {
        when (action) {
            is SourceSettingsAction.Change -> change(action.setting)
        }
    }

    private fun change(setting: SourceSetting) {
        val source = source ?: return

        state.update { shown ->
            shown.copy(settings = shown.settings.map { if (it.key == setting.key) setting else it })
        }

        // One after the other, in the order of the member, and to the end even when the page closes.
        viewModelScope.launch { withContext(NonCancellable) { writes.withLock { source.keep(setting) } } }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { SourceSettingsViewModel(createSavedStateHandle(), appContainer().sourceListRepository) }
        }
    }
}
