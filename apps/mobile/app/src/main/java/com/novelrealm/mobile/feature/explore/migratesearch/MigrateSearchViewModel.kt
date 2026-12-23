// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/ui/browse/migration/search/
// MigrateSearchViewModel.kt.
// Modified for Novel Realm: the search of SearchViewModel is SourceSearches, on the target sources of the migration;
// the novel picked goes back to the migration list under it, when there is one.
package com.novelrealm.mobile.feature.explore.migratesearch

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.data.migration.migrate.MigrationNovels
import com.novelrealm.mobile.core.data.migration.search.CandidateRepository
import com.novelrealm.mobile.core.data.migration.search.MigrationPick
import com.novelrealm.mobile.core.data.migration.search.MigrationPickStore
import com.novelrealm.mobile.core.ui.backstack.toRoute
import com.novelrealm.mobile.di.appContainer
import com.novelrealm.mobile.feature.explore.globalsearch.GlobalSearchAction
import com.novelrealm.mobile.feature.explore.globalsearch.GlobalSearchUiState
import com.novelrealm.mobile.feature.explore.sourcesearch.SearchItemResult
import com.novelrealm.mobile.feature.explore.sourcesearch.SourceSearches
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Mihon's manual search of a migration: the target sources searched for the title of the novel, or the member's. */
class MigrateSearchViewModel(
    private val candidateRepository: CandidateRepository,
    private val migrationNovels: MigrationNovels,
    private val migrationPickStore: MigrationPickStore,
    saved: SavedStateHandle,
) : ViewModel() {
    private val route = saved.toRoute<MigrateSearchRoute>()
    private val state = MutableStateFlow(MigrateSearchUiState(fromList = route.fromList))
    val uiState: StateFlow<MigrateSearchUiState> = state.asStateFlow()

    // Its headers open no source, unlike those of the global search: searching again is the way to ask one that failed.
    private val searches = SourceSearches(candidateRepository.globalSearch, viewModelScope,
        keeps = { it is SearchItemResult.Success }) { query, items ->
        updateSearch { it.copy(searchedQuery = query, items = items) }
    }

    init {
        viewModelScope.launch {
            candidateRepository.globalSearch.hasResultsOnly.collect { only ->
                updateSearch { it.copy(onlyShowHasResults = only) }
            }
        }

        viewModelScope.launch {
            val novel = migrationNovels.novel(route.novelId)

            updateSearch { it.copy(searchQuery = novel?.title.orEmpty(), currentSourceId = novel?.source) }
            search()
        }
    }

    fun onAction(action: MigrateSearchAction) {
        when (action) {
            is MigrateSearchAction.Search -> onSearch(action.action)
            is MigrateSearchAction.Pick -> {
                migrationPickStore.leave(MigrationPick(route.novelId, action.novel))
                state.update { it.copy(picked = true) }
            }
        }
    }

    private fun onSearch(action: GlobalSearchAction) {
        when (action) {
            is GlobalSearchAction.ChangeQuery -> updateSearch { it.copy(searchQuery = action.query) }
            GlobalSearchAction.Search -> viewModelScope.launch { search() }
            is GlobalSearchAction.SetPinnedOnly -> Unit
            GlobalSearchAction.ToggleHasResults -> candidateRepository.globalSearch.toggleHasResultsOnly()
        }
    }

    /** Mihon's search of the sources of the migration, in the order the member gave them. */
    private suspend fun search() {
        val query = state.value.search.searchQuery?.trim()?.takeIf { it.isNotEmpty() } ?: return

        searches.search(query, candidateRepository.chosenSources())
    }

    private fun updateSearch(change: (GlobalSearchUiState) -> GlobalSearchUiState) =
        state.update { it.copy(search = change(it.search)) }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = appContainer()

                MigrateSearchViewModel(container.candidateRepository, container.migrations,
                    container.migrationPickStore, createSavedStateHandle())
            }
        }
    }
}
