// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88,
// app/src/main/java/eu/kanade/presentation/more/settings/screen/SettingsLibraryScreen.kt (the preferences it reads
// and the writes of its rows).
// Modified for Novel Realm: a view model of its own; the default category kept by uuid with whether to ask beside it;
// the automatic update a preference of the phone alone, which the library update schedules itself from.
package com.novelrealm.mobile.feature.settings.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.data.library.shelf.CategoryEditRepository
import com.novelrealm.mobile.core.preference.library.LibraryPreferences
import com.novelrealm.mobile.di.appContainer
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsLibraryViewModel(
    private val categoryEditRepository: CategoryEditRepository,
    private val libraryPreferences: LibraryPreferences,
) : ViewModel() {

    val uiState: StateFlow<SettingsLibraryUiState> = combine(
        categoryEditRepository.categories(),
        combine(libraryPreferences.askCategory.changes(), libraryPreferences.defaultCategory.changes(),
            ::CategoryDefault),
        libraryPreferences.categorizedDisplaySettings.changes(),
        updateChoice(),
        combine(libraryPreferences.swipeToStartAction.changes(), libraryPreferences.swipeToEndAction.changes(),
            libraryPreferences.markDuplicateReadChapterAsRead.changes(),
            libraryPreferences.hideMissingChapters.changes(),
            ::ChapterBehavior),
        ::SettingsLibraryUiState,
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5.seconds), SettingsLibraryUiState(
        behavior = ChapterBehavior(libraryPreferences.swipeToStartAction.get(),
            libraryPreferences.swipeToEndAction.get(), libraryPreferences.markDuplicateReadChapterAsRead.get(),
            libraryPreferences.hideMissingChapters.get()),
        categoryDefault = CategoryDefault(libraryPreferences.askCategory.get(),
            libraryPreferences.defaultCategory.get()),
    ))

    fun onAction(action: SettingsLibraryAction) {
        when (action) {
            is SettingsLibraryAction.SetDefaultCategory -> setDefaultCategory(action.choice)
            is SettingsLibraryAction.SetCategorizedDisplay -> setCategorizedDisplay(action.enabled)
            is SettingsLibraryAction.SetSwipeToStart -> libraryPreferences.swipeToStartAction.set(action.swipe)
            is SettingsLibraryAction.SetSwipeToEnd -> libraryPreferences.swipeToEndAction.set(action.swipe)
            is SettingsLibraryAction.SetMarkDuplicates ->
                libraryPreferences.markDuplicateReadChapterAsRead.set(action.choices)
            is SettingsLibraryAction.SetHideMissing -> libraryPreferences.hideMissingChapters.set(action.enabled)
            is SettingsLibraryAction.SetUpdateInterval -> libraryPreferences.autoUpdateInterval.set(action.hours)
            is SettingsLibraryAction.SetDeviceRestrictions ->
                libraryPreferences.autoUpdateDeviceRestrictions.set(action.restrictions)
            is SettingsLibraryAction.SetUpdateCategories -> {
                libraryPreferences.updateCategories.set(action.included)
                libraryPreferences.updateCategoriesExclude.set(action.excluded)
            }
            is SettingsLibraryAction.SetRefreshMetadata -> libraryPreferences.autoUpdateMetadata.set(action.enabled)
            is SettingsLibraryAction.SetNovelRestrictions ->
                libraryPreferences.autoUpdateNovelRestrictions.set(action.restrictions)
            is SettingsLibraryAction.SetShowUpdatesCount -> libraryPreferences.newShowUpdatesCount.set(action.enabled)
        }
    }

    private fun setDefaultCategory(choice: String) {
        val ask = choice == ASK_CATEGORY

        libraryPreferences.askCategory.set(ask)

        if (!ask) libraryPreferences.defaultCategory.set(choice)
    }

    // Mihon gives every category the library's order back once they stop keeping their own
    private fun setCategorizedDisplay(enabled: Boolean) {
        libraryPreferences.categorizedDisplaySettings.set(enabled)

        if (!enabled) viewModelScope.launch { categoryEditRepository.resetFlags() }
    }

    private fun updateChoice(): Flow<LibraryUpdateChoice> = combine(
        combine(libraryPreferences.autoUpdateInterval.changes(),
            libraryPreferences.autoUpdateDeviceRestrictions.changes(), ::Pair),
        combine(libraryPreferences.updateCategories.changes(), libraryPreferences.updateCategoriesExclude.changes(),
            ::Pair),
        libraryPreferences.autoUpdateMetadata.changes(),
        libraryPreferences.autoUpdateNovelRestrictions.changes(),
        libraryPreferences.newShowUpdatesCount.changes(),
    ) { (interval, devices), (included, excluded), metadata, novels, count ->
        LibraryUpdateChoice(interval, devices, included, excluded, metadata, novels, count)
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = appContainer()

                SettingsLibraryViewModel(container.library.categoryEditRepository, container.libraryPreferences)
            }
        }
    }
}
