// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/ui/library/LibraryViewModel.kt
// (the library flow, getLibraryItemPreferencesFlow, getFavoritesFlow, displayPreferences and hasActiveFilters).
// Modified for Novel Realm: manga renamed novel; no trackers; the sources read from the phone's table of sources; a
// search that is cleared applies at once, only typing waits; the categories take the library's sort unless they keep
// display settings of their own; the display and the item preferences also read at once, for a first frame.
package com.novelrealm.mobile.feature.library.pipeline

import com.novelrealm.mobile.core.data.category.Category
import com.novelrealm.mobile.core.data.library.shelf.LibraryShelfRepository
import com.novelrealm.mobile.core.data.library.shelf.ShelfSource
import com.novelrealm.mobile.core.data.novel.LibraryNovel
import com.novelrealm.mobile.core.preference.library.LibraryPreferences
import com.novelrealm.mobile.core.preference.settings.BasePreferences
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

private val SEARCH_DEBOUNCE = 250.milliseconds

/**
 * Mihon's pipeline of the library: `libraryView`, the categories and the preferences read once each, then the
 * filters, the search, the grouping by category and the sort, all on the repository's computation dispatcher.
 */
class LibraryPipeline(
    private val repository: LibraryShelfRepository,
    private val preferences: LibraryPreferences,
    private val basePreferences: BasePreferences,
) {

    @OptIn(FlowPreview::class)
    fun library(searchQuery: Flow<String?>): Flow<Library> = combine(
        searchQuery.debounce { if (it.isNullOrEmpty()) 0L else SEARCH_DEBOUNCE.inWholeMilliseconds },
        categories(),
        favorites(),
        itemPreferences(),
        preferences.randomSortSeed.changes(),
    ) { query, categories, favorites, itemPreferences, seed ->
        val showSystemCategory = favorites.any { 0L in it.libraryNovel.categories }

        LibraryData(true, showSystemCategory, categories, favorites.applyFilters(itemPreferences).applySearch(query),
            seed)
    }
        .distinctUntilChanged()
        .map { data ->
            val grouped = data.favorites.applyGrouping(data.categories, data.showSystemCategory)

            Library(data, grouped.applySort(data.favoritesById, data.randomSeed))
        }
        .flowOn(repository.computation)

    fun display(): Flow<LibraryDisplay> = combine(listOf<Flow<Any>>(preferences.displayMode.changes(),
        preferences.portraitColumns.changes(), preferences.landscapeColumns.changes(),
        preferences.categoryTabs.changes(), preferences.categoryNumberOfItems.changes(),
        preferences.showContinueReadingButton.changes())) { currentDisplay() }

    /**
     * The display as the preferences hold it now, read at once as Mihon's sheet reads each preference, so that a
     * screen's first frame shows it rather than the defaults.
     */
    fun currentDisplay(): LibraryDisplay = LibraryDisplay(preferences.displayMode.get(),
        preferences.portraitColumns.get(), preferences.landscapeColumns.get(), preferences.categoryTabs.get(),
        preferences.categoryNumberOfItems.get(), preferences.showContinueReadingButton.get())

    /**
     * The categories, each in the library's order unless the categories keep display settings of their own, as
     * Mihon's preference sortingMode stands for every category then.
     */
    private fun categories(): Flow<List<Category>> = combine(
        repository.categories(),
        preferences.categorizedDisplaySettings.changes(),
        preferences.sortingMode.changes(),
    ) { categories, own, sort -> if (own) categories else categories.map { it.sortedAs(sort) } }

    fun hasActiveFilters(): Flow<Boolean> = itemPreferences().map { it.filters.active }.distinctUntilChanged()

    private fun favorites(): Flow<List<LibraryItem>> = combine(
        repository.favorites(),
        itemPreferences(),
        repository.sources(),
        repository.downloads.changes,
    ) { novels, itemPreferences, sources, _ ->
        val downloadCounts = repository.downloads.counts(novels.map { it.novel })

        novels.map { itemOf(it, sources[it.novel.listedBy], downloadCounts[it.id] ?: 0, itemPreferences) }
    }

    private fun itemOf(novel: LibraryNovel, source: ShelfSource?, downloadCount: Int,
        itemPreferences: ItemPreferences): LibraryItem {
        val language = source?.language.orEmpty()

        return LibraryItem(
            libraryNovel = novel,
            downloadCount = downloadCount,
            unreadCount = novel.unreadCount,
            sourceName = source?.name.orEmpty().lowercase(),
            sourceLanguage = language,
            badges = LibraryItem.Badges(
                downloadCount = if (itemPreferences.downloadBadge) downloadCount else 0,
                unreadCount = if (itemPreferences.unreadBadge) novel.unreadCount else 0,
                sourceLanguage = if (itemPreferences.languageBadge) language else "",
            ),
        )
    }

    fun itemPreferences(): Flow<ItemPreferences> = combine(listOf<Flow<Any>>(preferences.downloadBadge.changes(),
        preferences.unreadBadge.changes(), preferences.languageBadge.changes(),
        preferences.autoUpdateNovelRestrictions.changes(), basePreferences.downloadedOnly.changes(),
        preferences.filterDownloaded.changes(), preferences.filterUnread.changes(), preferences.filterStarted.changes(),
        preferences.filterBookmarked.changes(), preferences.filterCompleted.changes(),
        preferences.filterIntervalCustom.changes())) { currentItemPreferences() }

    /** The filters and badges as the preferences hold them now, read at once as [currentDisplay] is. */
    fun currentItemPreferences(): ItemPreferences {
        val filters = ItemFilters(preferences.filterDownloaded.get(), preferences.filterUnread.get(),
            preferences.filterStarted.get(), preferences.filterBookmarked.get(), preferences.filterCompleted.get(),
            preferences.filterIntervalCustom.get())
        val skipOutsideReleasePeriod =
            LibraryPreferences.NOVEL_OUTSIDE_RELEASE_PERIOD in preferences.autoUpdateNovelRestrictions.get()

        return ItemPreferences(preferences.downloadBadge.get(), preferences.unreadBadge.get(),
            preferences.languageBadge.get(), skipOutsideReleasePeriod, basePreferences.downloadedOnly.get(), filters)
    }
}
