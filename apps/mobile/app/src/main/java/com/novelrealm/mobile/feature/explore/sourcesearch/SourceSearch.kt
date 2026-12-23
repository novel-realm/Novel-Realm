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
// SearchViewModel.kt (SearchItemResult).
// Modified for Novel Realm: the results of a source are the rows of the phone its novels are stored as, each the flow
// of its row.
package com.novelrealm.mobile.feature.explore.sourcesearch

import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.source.sources.SourceEntry
import kotlinx.coroutines.flow.StateFlow

/** The search of one source and how far it went. */
data class SourceSearch(val source: SourceEntry, val result: SearchItemResult)

sealed interface SearchItemResult {

    val hasResults: Boolean get() = this is Success && novels.isNotEmpty()

    data object Loading : SearchItemResult

    data class Error(val error: Throwable) : SearchItemResult

    data class Success(val novels: List<StateFlow<Novel>>) : SearchItemResult
}
