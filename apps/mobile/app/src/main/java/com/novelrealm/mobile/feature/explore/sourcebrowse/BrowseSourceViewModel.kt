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
// BrowseSourceViewModel.kt.
// Modified for Novel Realm: one onAction entry; closing the search goes back to the popular novels rather than leaving
// the screen; the default filters, which a source may read from a file, are built off the main thread; a source whose
// extension is gone shows the name the phone stored for it, and opens once the member adds the extension;
// the long press of a cover goes through FavoriteToggles; the cards kept while the browse is hidden, behind a gate.
package com.novelrealm.mobile.feature.explore.sourcebrowse

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.filter
import androidx.paging.map
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.source.browse.BrowseFavoriteRepository
import com.novelrealm.mobile.core.data.source.browse.SourceBrowseRepository
import com.novelrealm.mobile.core.data.source.browse.SourceListing
import com.novelrealm.mobile.core.data.source.catalogue.CatalogueSource
import com.novelrealm.mobile.core.data.source.filter.FilterList
import com.novelrealm.mobile.core.database.driver.SubscriberGate
import com.novelrealm.mobile.core.preference.library.LibraryDisplayMode
import com.novelrealm.mobile.core.preference.library.LibraryPreferences
import com.novelrealm.mobile.core.preference.settings.SourcePreferences
import com.novelrealm.mobile.core.ui.backstack.toRoute
import com.novelrealm.mobile.di.appContainer
import com.novelrealm.mobile.feature.explore.favorite.FavoriteQuestion
import com.novelrealm.mobile.feature.explore.favorite.FavoriteToggles
import com.novelrealm.mobile.feature.explore.novelgrid.BrowseLayout
import com.novelrealm.mobile.feature.explore.novelgrid.GridColumns
import java.util.Locale
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus

/** How long a card's row stays observed once off the screen, as Mihon's browse. */
private val STOP_TIMEOUT = 5.seconds

/**
 * The browse of one source: its popular or latest novels, or a search with its filters, page by page, each page stored
 * as rows of the phone and each card following its row, so that a novel joining the library shows at once.
 */
class BrowseSourceViewModel(
    private val sourceBrowseRepository: SourceBrowseRepository,
    browseFavoriteRepository: BrowseFavoriteRepository,
    private val sourcePreferences: SourcePreferences,
    private val libraryPreferences: LibraryPreferences,
    saved: SavedStateHandle,
) : ViewModel() {
    private val route = saved.toRoute<BrowseSourceRoute>()
    private val gate = SubscriberGate()
    private val state = MutableStateFlow(BrowseSourceUiState(
        sourceId = route.sourceId,
        listing = if (route.latest) SourceListing.Latest else SourceListing.Popular,
        layout = sourcePreferences.sourceDisplayMode.get().browseLayout(),
        columns = libraryPreferences.columns(),
    ))

    val uiState: StateFlow<BrowseSourceUiState> =
        state.stateIn(viewModelScope + gate, gate.whileSubscribed(STOP_TIMEOUT), state.value)
    private var source: CatalogueSource? = null
    private val favorites = FavoriteToggles(browseFavoriteRepository, viewModelScope) { change ->
        state.update { it.copy(favorite = change(it.favorite)) }
    }

    init {
        viewModelScope.launch { open() }
    }

    fun onAction(action: BrowseSourceAction) {
        when (action) {
            is BrowseSourceAction.SelectListing -> {
                resetFilters()
                show(if (action.latest) SourceListing.Latest else SourceListing.Popular, toolbarQuery = null)
            }
            is BrowseSourceAction.ChangeQuery -> changeQuery(action.query)
            is BrowseSourceAction.Search -> search(query = action.query)
            is BrowseSourceAction.AddExtension -> sourceBrowseRepository.addExtension(action.key)
            is BrowseSourceAction.ShowFilters -> state.update { it.copy(filtersShown = action.shown) }
            is BrowseSourceAction.UpdateFilters -> state.update { it.copy(filters = FilterList(action.filters.list)) }
            BrowseSourceAction.ResetFilters -> resetFilters()
            BrowseSourceAction.ApplyFilters -> search(filters = state.value.filters)
            is BrowseSourceAction.SetLayout -> {
                sourcePreferences.sourceDisplayMode.set(action.layout.displayMode())
                state.update { it.copy(layout = action.layout) }
            }
            BrowseSourceAction.ReadColumns -> state.update { it.copy(columns = libraryPreferences.columns()) }
            else -> onFavoriteAction(action)
        }
    }

    private fun onFavoriteAction(action: BrowseSourceAction) {
        when (action) {
            is BrowseSourceAction.Hold -> favorites.hold(action.novel)
            is BrowseSourceAction.AddDuplicate -> favorites.addDuplicate(action.question)
            is BrowseSourceAction.ChooseCategories -> favorites.choose(action.question, action.categoryIds)
            BrowseSourceAction.DismissDialog -> favorites.dismiss()
            BrowseSourceAction.ConfirmRemoval ->
                (state.value.favorite.question as? FavoriteQuestion.Remove)?.let(favorites::remove)
            else -> Unit
        }
    }

    private suspend fun open() {
        val found = sourceBrowseRepository.source(route.sourceId) ?: awaitAdded()
        val filters = sourceBrowseRepository.filters(found)

        source = found
        sourceBrowseRepository.markUsed(found.id)
        state.update {
            it.copy(source = BrowsedSource(found.name, found.supportsLatest, sourceBrowseRepository.homeUrl(found)),
                missing = null, filters = filters)
        }

        val query = route.query

        when {
            query == null -> show(state.value.listing, toolbarQuery = null)
            route.genre -> searchGenre(query)
            else -> search(query = query)
        }
    }

    /** Says the source is missing until its extension is added, from here or from the list of the extensions. */
    private suspend fun awaitAdded(): CatalogueSource {
        val missing = missingSource()

        state.update { it.copy(missing = missing) }

        return sourceBrowseRepository.awaitSource(route.sourceId)
    }

    /** Mihon's StubSource of a source no extension gives: its name and language as stored, its id while unknown. */
    private suspend fun missingSource(): MissingSource {
        val stored = sourceBrowseRepository.storedSource(route.sourceId)
            ?.takeIf { it.name.isNotBlank() && it.language.isNotBlank() }
        val label = stored?.let { "${it.name} (${it.language.uppercase(Locale.ROOT)})" } ?: route.sourceId.toString()

        return MissingSource(stored?.name, label, stored?.takeIf { it.installed }?.key)
    }

    private fun show(listing: SourceListing, toolbarQuery: String?) {
        val browsed = source ?: return

        val pages = sourceBrowseRepository.novels(browsed, listing).asCards().cachedIn(viewModelScope)
        val hide = sourcePreferences.hideInLibraryItems.get()
        val visible = if (!hide) pages else {
            pages.combine(sourceBrowseRepository.favoriteIds(browsed.id)) { page, hidden ->
                page.filter { it.value.id !in hidden }
            }
        }

        state.update {
            it.copy(listing = listing, toolbarQuery = toolbarQuery, novels = visible, hideInLibraryItems = hide)
        }
    }

    /**
     * Mihon's paging map: each novel of a page follows its row while its card is on the screen, and keeps it while the
     * browse is hidden, its changes held by the gate until the browse shows again.
     */
    private fun Flow<PagingData<Novel>>.asCards(): Flow<PagingData<StateFlow<Novel>>> = map { page ->
        page.map { novel ->
            sourceBrowseRepository.subscribe(novel)
                .stateIn(viewModelScope + gate, gate.whileShown(STOP_TIMEOUT), novel)
        }
    }

    private fun changeQuery(query: String?) {
        val listing = state.value.listing

        state.update { it.copy(toolbarQuery = query) }

        if (query == null && listing is SourceListing.Search && listing.query.isNotBlank()) {
            show(SourceListing.Popular, toolbarQuery = null)
        }
    }

    private fun resetFilters() {
        val browsed = source ?: return

        viewModelScope.launch {
            val defaults = sourceBrowseRepository.filters(browsed)

            state.update { it.copy(filters = defaults) }
        }
    }

    /** Mihon's search: the query and the filters of the current search, each replaced when given. */
    private fun search(query: String? = null, filters: FilterList? = null) {
        val browsed = source ?: return

        viewModelScope.launch {
            val searching = state.value.listing is SourceListing.Search
            val fresh = if (searching) null else sourceBrowseRepository.filters(browsed)
            // A search that began while the default filters were read is the one this search goes on from.
            val current = state.value.listing as? SourceListing.Search ?: SourceListing.Search("", checkNotNull(fresh))
            val next = current.copy(query = query ?: current.query, filters = filters ?: current.filters)

            show(next, toolbarQuery = next.query)
        }
    }

    /** Mihon's genre search: the filter of [genre] when the source has one, otherwise a search of its name. */
    private suspend fun searchGenre(genre: String) {
        val defaults = sourceBrowseRepository.filters(source ?: return)
        val listing = SourceListing.Search(query = if (selectGenre(defaults, genre)) "" else genre, filters = defaults)

        state.update { it.copy(filters = defaults) }
        show(listing, toolbarQuery = listing.query.ifEmpty { null })
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = appContainer()

                BrowseSourceViewModel(container.sourceBrowseRepository, container.explorer.browseFavoriteRepository,
                    container.sourcePreferences, container.libraryPreferences, createSavedStateHandle())
            }
        }
    }
}

private fun LibraryPreferences.columns() = GridColumns(portraitColumns.get(), landscapeColumns.get())

// Mihon's browse draws the cover-only grid as the compact one, which the browse here has.
private fun LibraryDisplayMode.browseLayout() = when (this) {
    LibraryDisplayMode.ComfortableGrid -> BrowseLayout.Comfortable
    LibraryDisplayMode.CompactGrid, LibraryDisplayMode.CoverOnlyGrid -> BrowseLayout.Compact
    LibraryDisplayMode.List -> BrowseLayout.List
}

private fun BrowseLayout.displayMode() = when (this) {
    BrowseLayout.Comfortable -> LibraryDisplayMode.ComfortableGrid
    BrowseLayout.Compact -> LibraryDisplayMode.CompactGrid
    BrowseLayout.List -> LibraryDisplayMode.List
}
