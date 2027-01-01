// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/ui/browse/source/browse/
// BrowseSourceViewModel.kt (State).
// Modified for Novel Realm: the pages of the listing are part of the state, which the screen collects, each novel the
// flow of its row; the question or the notice of a long press too; the extension that gives back a missing source.
package com.novelrealm.mobile.feature.explore.sourcebrowse

import androidx.paging.PagingData
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.source.browse.SourceListing
import com.novelrealm.mobile.core.data.source.filter.FilterList
import com.novelrealm.mobile.core.ui.favorite.FavoritePrompt
import com.novelrealm.mobile.feature.explore.novelgrid.BrowseLayout
import com.novelrealm.mobile.feature.explore.novelgrid.GridColumns
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow

data class BrowseSourceUiState(
    val sourceId: Long,
    val source: BrowsedSource? = null,
    /** No added extension gives the source any more: Mihon's stub source, as the phone stored it. */
    val missing: MissingSource? = null,
    val listing: SourceListing = SourceListing.Popular,
    val filters: FilterList = FilterList(),
    val toolbarQuery: String? = null,
    val novels: Flow<PagingData<StateFlow<Novel>>> = emptyFlow(),
    val filtersShown: Boolean = false,
    val hideInLibraryItems: Boolean = false,
    val layout: BrowseLayout = BrowseLayout.Compact,
    val columns: GridColumns = GridColumns(),
    val favorite: FavoritePrompt = FavoritePrompt(),
) {
    val searching: Boolean get() = listing is SourceListing.Search
}

/** What the screen shows of the source it browses. */
data class BrowsedSource(val id: Long, val name: String, val supportsLatest: Boolean, val homeUrl: String?)

/**
 * Mihon's StubSource: the [name] of a source whose extension is gone, and its [label], with its language. The member
 * adds back the extension [extensionKey], null when the index no longer lists it.
 */
data class MissingSource(val name: String?, val label: String, val extensionKey: String? = null)
