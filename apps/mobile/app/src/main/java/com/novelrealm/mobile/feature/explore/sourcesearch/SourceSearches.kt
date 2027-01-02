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
// SearchViewModel.kt (search, updateItems, updateItem and getManga).
// Modified for Novel Realm: a class both searches hold, where Mihon's extend one view model; the sources come in the
// order they show in, so that a source with results only moves ahead of those without; the sources are searched, five
// at a time, by the repository, each through the limiter of its host; a result follows its row as a StateFlow, where
// Mihon's screen produces its state.
package com.novelrealm.mobile.feature.explore.sourcesearch

import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.source.catalogue.sourceResult
import com.novelrealm.mobile.core.data.source.globalsearch.GlobalSearchRepository
import com.novelrealm.mobile.core.data.source.sources.SourceEntry
import com.novelrealm.mobile.core.sitenetwork.checks.Unattended
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** How long a result's row stays observed once off the screen. */
private const val RESULT_STOP_TIMEOUT_MILLIS = 5_000L

/**
 * One query on several sources at once, for the global search and the manual search of a migration: each source fills
 * in as its site answers, and [show] receives the sources of the query, those with results first. Searched again, the
 * same query asks only the sources whose result does not satisfy [keeps].
 */
class SourceSearches(
    private val repository: GlobalSearchRepository,
    private val scope: CoroutineScope,
    private val keeps: (SearchItemResult) -> Boolean,
    private val show: (query: String, items: List<SourceSearch>) -> Unit,
) {

    private var searchedQuery: String? = null
    private var searches = emptyList<SourceSearch>()
    private var job: Job? = null

    /** Searches [sources], given in the order they show in, for [query]. */
    fun search(query: String, sources: List<SourceEntry>) {
        val kept = searches.filter { query == searchedQuery && keeps(it.result) }
            .associate { it.source.id to it.result }

        job?.cancel()
        searchedQuery = query
        update(query, sources.map { SourceSearch(it, kept[it.id] ?: SearchItemResult.Loading) })

        job = scope.launch(Unattended) {
            sources.filter { it.id !in kept }.forEach { source -> launch { ask(source, query) } }
        }
    }

    private suspend fun ask(source: SourceEntry, query: String) {
        val result = sourceResult { repository.search(source.id, query) }
            .fold({ novels -> SearchItemResult.Success(novels.map { row(it) }) }, { SearchItemResult.Error(it) })

        update(query, searches.map { if (it.source.id == source.id) it.copy(result = result) else it })
    }

    private fun update(query: String, updated: List<SourceSearch>) {
        searches = updated
        show(query, updated.sortedBy { !it.result.hasResults })
    }

    private fun row(novel: Novel): StateFlow<Novel> = repository.subscribe(novel)
        .stateIn(scope, SharingStarted.WhileSubscribed(RESULT_STOP_TIMEOUT_MILLIS), novel)
}
