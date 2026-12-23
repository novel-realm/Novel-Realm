// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/ui/updates/UpdatesSettingsViewModel.kt.
// Modified for Novel Realm: the preferences read into one state instead of by the sheet; one onAction; no
// excluded-scanlator filter.
package com.novelrealm.mobile.feature.updates.filter

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.data.category.GetCategories
import com.novelrealm.mobile.core.preference.checkbox.TriStateFilter
import com.novelrealm.mobile.core.preference.store.Preference
import com.novelrealm.mobile.core.preference.store.getAndSet
import com.novelrealm.mobile.core.preference.updates.UpdatesPreferences
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** The filters of Updates: by state of the chapter, and by category of its novel. */
class UpdatesSettingsViewModel(
    private val updatesPreferences: UpdatesPreferences,
    getCategories: GetCategories,
) : ViewModel() {

    private val includedCategories = updatesPreferences.filterIncludedCategories

    private val excludedCategories = updatesPreferences.filterExcludedCategories

    private val filters = combine(updatesPreferences.filterDownloaded.changes(),
        updatesPreferences.filterUnread.changes(), updatesPreferences.filterStarted.changes(),
        updatesPreferences.filterBookmarked.changes(),
    ) { downloaded, unread, started, bookmarked -> UpdatesSettingsUiState(downloaded, unread, started, bookmarked) }

    val uiState: StateFlow<UpdatesSettingsUiState> = combine(filters, getCategories.subscribe(),
        includedCategories.changes(), excludedCategories.changes()) { state, categories, included, excluded ->
        state.copy(categories = categories.map { category ->
            val filter = when (category.settingKey) {
                in included -> TriStateFilter.ENABLED_IS
                in excluded -> TriStateFilter.ENABLED_NOT
                else -> TriStateFilter.DISABLED
            }

            UpdatesCategoryFilter(category.settingKey, category.name, filter)
        })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UpdatesSettingsUiState())

    fun onAction(action: UpdatesSettingsAction) {
        when (action) {
            is UpdatesSettingsAction.Toggle -> preference(action.filter).getAndSet { it.next() }
            is UpdatesSettingsAction.CycleCategory -> cycleCategory(action.key)
        }
    }

    private fun cycleCategory(key: String) {
        when (key) {
            in includedCategories.get() -> {
                includedCategories.getAndSet { it - key }
                excludedCategories.getAndSet { it + key }
            }

            in excludedCategories.get() -> excludedCategories.getAndSet { it - key }
            else -> includedCategories.getAndSet { it + key }
        }
    }

    private fun preference(filter: UpdatesFilterKind): Preference<TriStateFilter> = when (filter) {
        UpdatesFilterKind.Downloaded -> updatesPreferences.filterDownloaded
        UpdatesFilterKind.Unread -> updatesPreferences.filterUnread
        UpdatesFilterKind.Started -> updatesPreferences.filterStarted
        UpdatesFilterKind.Bookmarked -> updatesPreferences.filterBookmarked
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = appContainer()

                UpdatesSettingsViewModel(container.updatesPreferences, container.interactors.getCategories)
            }
        }
    }
}
