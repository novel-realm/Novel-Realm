// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/ui/browse/source/globalsearch/
// SearchViewModel.kt and GlobalSearchViewModel.kt.
// Modified for Novel Realm: one onAction entry; the search itself is SourceSearches, which the manual search of a
// migration shares; the filter of the sources with results is kept in the preferences of the sources, as Mihon's
// globalSearchFilterState.
package com.novelrealm.mobile.feature.explore.globalsearch

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.data.source.globalsearch.GlobalSearchRepository
import com.novelrealm.mobile.core.ui.backstack.toRoute
import com.novelrealm.mobile.di.appContainer
import com.novelrealm.mobile.feature.explore.sourcesearch.SearchItemResult
import com.novelrealm.mobile.feature.explore.sourcesearch.SourceSearches
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The search of the sources at once: each row fills in as its source answers. */
class GlobalSearchViewModel(private val globalSearchRepository: GlobalSearchRepository, saved: SavedStateHandle) :
    ViewModel() {
    private val state = MutableStateFlow(GlobalSearchUiState(searchQuery = saved.toRoute<GlobalSearchRoute>().query))
    val uiState: StateFlow<GlobalSearchUiState> = state.asStateFlow()
    private var lastQuery: String? = null
    private var lastPinnedOnly: Boolean? = null
    private var searchJob: Job? = null
    private val searches = SourceSearches(globalSearchRepository, viewModelScope,
        keeps = { it !is SearchItemResult.Loading }) { query, items ->
        state.update { it.copy(searchedQuery = query, items = items) }
    }

    init {
        viewModelScope.launch {
            globalSearchRepository.hasResultsOnly.collect { only ->
                state.update { it.copy(onlyShowHasResults = only) }
            }
        }

        search()
    }

    fun onAction(action: GlobalSearchAction) {
        when (action) {
            is GlobalSearchAction.ChangeQuery -> state.update { it.copy(searchQuery = action.query) }
            GlobalSearchAction.Search -> search()
            is GlobalSearchAction.SetPinnedOnly -> {
                state.update { it.copy(pinnedOnly = action.pinnedOnly) }
                search()
            }
            GlobalSearchAction.ToggleHasResults -> globalSearchRepository.toggleHasResultsOnly()
        }
    }

    /** Mihon's search: a source keeps what it found for the same query, and only those still loading are asked. */
    private fun search() {
        val query = state.value.searchQuery?.trim()?.takeIf { it.isNotEmpty() } ?: return
        val pinnedOnly = state.value.pinnedOnly

        if (lastQuery == query && lastPinnedOnly == pinnedOnly) return

        lastQuery = query
        lastPinnedOnly = pinnedOnly
        searchJob?.cancel()

        searchJob = viewModelScope.launch {
            val anyAdded = globalSearchRepository.hasSources()

            state.update { it.copy(anyAdded = anyAdded) }
            searches.search(query, globalSearchRepository.sources(pinnedOnly))
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { GlobalSearchViewModel(appContainer().globalSearchRepository, createSavedStateHandle()) }
        }
    }
}
