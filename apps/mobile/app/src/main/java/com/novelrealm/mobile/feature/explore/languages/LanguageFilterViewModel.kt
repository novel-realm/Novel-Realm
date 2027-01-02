// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/ui/browse/source/
// SourcesFilterViewModel.kt and app/src/main/java/eu/kanade/tachiyomi/ui/browse/extension/ExtensionFilterViewModel.kt.
// Modified for Novel Realm: one ViewModel for both filters, which share Mihon's preference of the enabled languages.
package com.novelrealm.mobile.feature.explore.languages

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.data.source.extensions.ExtensionListRepository
import com.novelrealm.mobile.core.data.source.sources.SourceListRepository
import com.novelrealm.mobile.core.ui.backstack.toRoute
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** The languages Explorer shows, and in the Sources mode the sources it hides. */
class LanguageFilterViewModel(
    private val sourceListRepository: SourceListRepository,
    extensionListRepository: ExtensionListRepository,
    saved: SavedStateHandle,
) : ViewModel() {
    private val sources = saved.toRoute<LanguageFilterRoute>().sources

    private val groups: Flow<List<LanguageGroup>> = if (sources) {
        combine(sourceListRepository.languagesWithSources, sourceListRepository.enabledLanguages, ::sourceGroups)
    } else {
        combine(extensionListRepository.languages, sourceListRepository.enabledLanguages, ::languageGroups)
    }

    val uiState: StateFlow<LanguageFilterUiState> =
        groups.map { LanguageFilterUiState(sources, isLoading = false, groups = it) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, LanguageFilterUiState(sources))

    fun onAction(action: LanguageFilterAction) {
        when (action) {
            is LanguageFilterAction.ToggleLanguage -> sourceListRepository.toggleLanguage(action.language)
            is LanguageFilterAction.ToggleSource -> sourceListRepository.toggleHidden(action.sourceId)
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = appContainer()

                LanguageFilterViewModel(container.sourceListRepository, container.extensionListRepository,
                    createSavedStateHandle())
            }
        }
    }
}
