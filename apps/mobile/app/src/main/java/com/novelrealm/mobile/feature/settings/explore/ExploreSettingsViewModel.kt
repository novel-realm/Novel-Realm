// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, the preferences read and written by app/src/main/java/eu/kanade/presentation/
// more/settings/screen/SettingsBrowseScreen.kt.
// Modified for Novel Realm: a view model rather than preferences read in the composable; the content is allowed or not
// without asking for the lock of the phone.
package com.novelrealm.mobile.feature.settings.explore

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.data.extension.repos.RepositoryStore
import com.novelrealm.mobile.core.data.source.definition.ContentRating
import com.novelrealm.mobile.core.preference.settings.SourcePreferences
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ExploreSettingsViewModel(
    private val preferences: SourcePreferences,
    repositoryStore: RepositoryStore,
) : ViewModel() {

    val uiState: StateFlow<ExploreSettingsUiState> = combine(
        preferences.hideInLibraryItems.changes(),
        repositoryStore.repositories,
        preferences.hiddenRatings.changes(),
        preferences.applyRatingsToInstalled.changes(),
    ) { hideInLibrary, repositories, hidden, applyToInstalled ->
        ExploreSettingsUiState(hideInLibrary, repositories.orEmpty().size, ContentRating.entries.toSet() - hidden,
            applyToInstalled)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), ExploreSettingsUiState())

    init {
        viewModelScope.launch { repositoryStore.read() }
    }

    fun onAction(action: ExploreSettingsAction) {
        when (action) {
            is ExploreSettingsAction.HideInLibrary -> preferences.hideInLibraryItems.set(action.on)
            is ExploreSettingsAction.AllowRatings ->
                preferences.hiddenRatings.set(ContentRating.entries.toSet() - action.ratings)
            is ExploreSettingsAction.ApplyToInstalled -> preferences.applyRatingsToInstalled.set(action.on)
        }
    }

    companion object {
        private const val STOP_TIMEOUT_MILLIS = 5_000L

        val Factory = viewModelFactory {
            initializer {
                val container = appContainer()

                ExploreSettingsViewModel(container.sourcePreferences, container.repositoryStore)
            }
        }
    }
}
