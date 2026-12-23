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
// SearchViewModel.kt (State).
// Modified for Novel Realm: the sources searched and their results are those of SourceSearches.
package com.novelrealm.mobile.feature.explore.globalsearch

import com.novelrealm.mobile.feature.explore.sourcesearch.SearchItemResult
import com.novelrealm.mobile.feature.explore.sourcesearch.SourceSearch

/**
 * The global search. [searchedQuery] is the query of the last search, null before the first one, while [searchQuery]
 * follows the bar as the member types. It is null while the title a migration searches for is read: a bar that starts
 * empty opens the keyboard. [picking] is Mihon's search of a migration, which searches the target sources of the
 * migration: it has no filter of the sources, and the header of a source opens nothing; [currentSourceId] is then the
 * source of the novel it searches for, which Mihon marks among the others. Without an extension the member added, not
 * [anyAdded], no choice of the sources finds one to search.
 */
data class GlobalSearchUiState(
    val searchQuery: String? = "",
    val pinnedOnly: Boolean = true,
    val onlyShowHasResults: Boolean = false,
    val items: List<SourceSearch> = emptyList(),
    val picking: Boolean = false,
    val searchedQuery: String? = null,
    val currentSourceId: Long? = null,
    val anyAdded: Boolean = true,
) {
    /** A search ran and found no source to ask. */
    val noSources: Boolean get() = searchedQuery != null && items.isEmpty()

    val progress: Int get() = items.count { it.result !is SearchItemResult.Loading }

    val total: Int get() = items.size

    val shownItems: List<SourceSearch>
        get() = if (onlyShowHasResults) items.filter { it.result.hasResults } else items
}
