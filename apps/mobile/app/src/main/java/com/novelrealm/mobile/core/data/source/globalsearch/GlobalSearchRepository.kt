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
// SearchViewModel.kt (getEnabledSources, getSelectedSources and the search of one source).
// Modified for Novel Realm: the sources of the added extensions; the first page of each source stored as rows of the
// phone in one transaction, as Mihon's search does through networkToLocalManga, or as the site gives it for the smart
// search of a migration.
package com.novelrealm.mobile.core.data.source.globalsearch

import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novellookup.toDomainNovel
import com.novelrealm.mobile.core.data.source.browse.BrowsedRows
import com.novelrealm.mobile.core.data.source.browse.siteCache
import com.novelrealm.mobile.core.data.source.catalogue.CatalogueSource
import com.novelrealm.mobile.core.data.source.http.uncachedUnlessKept
import com.novelrealm.mobile.core.data.source.novel.SNovel
import com.novelrealm.mobile.core.data.source.registry.SourceRegistry
import com.novelrealm.mobile.core.data.source.sources.SourceEntry
import com.novelrealm.mobile.core.data.source.sources.entry
import com.novelrealm.mobile.core.data.source.sources.sourceFilter
import com.novelrealm.mobile.core.preference.settings.SourcePreferences
import com.novelrealm.mobile.core.preference.store.toggle
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** As Mihon: five sources are searched at once, the others wait for a free place. */
private const val PARALLEL_SEARCHES = 5

/**
 * The search of every source at once, as Mihon's global search: the sources of the enabled languages that are not
 * hidden, the pinned ones first. Each search also passes the limiter of its host, in the client of the sites.
 */
class GlobalSearchRepository(
    private val registry: SourceRegistry,
    private val preferences: SourcePreferences,
    private val rows: BrowsedRows,
    ioDispatcher: CoroutineDispatcher,
) {
    private val searches = ioDispatcher.limitedParallelism(PARALLEL_SEARCHES)

    /** The sources a search reaches, only the pinned ones when [pinnedOnly], as Mihon's default. */
    suspend fun sources(pinnedOnly: Boolean): List<SourceEntry> {
        val filter = preferences.sourceFilter()
        val pinned = preferences.pinnedSources.get()

        return registry.getCatalogueSources()
            .filter { filter.shows(it, registry) }
            .map { it.entry(pinned) }
            .filter { !pinnedOnly || it.pinned }
            .sortedWith(compareBy({ !it.pinned }, { "${it.name.lowercase()} (${it.lang})" }))
    }

    /** Whether the member added an extension at all: without one, no filter of the search finds a source. */
    suspend fun hasSources(): Boolean = preferences.sourceFilter().let { filter ->
        registry.getCatalogueSources().any { filter.loads(it, registry) }
    }

    /** Mihon's filter of a global search that shows only the sources with results, kept from one search to the next. */
    val hasResultsOnly: Flow<Boolean> get() = preferences.globalSearchFilterState.changes()

    fun toggleHasResultsOnly() = preferences.globalSearchFilterState.toggle()

    /** Mihon's search of one source: the first page of [query] on [sourceId], as rows of the phone. */
    suspend fun search(sourceId: Long, query: String): List<Novel> {
        val novels = searchSite(sourceId, query).map { it.toDomainNovel(sourceId) }.distinctBy { it.url }

        return rows.networkToLocalNovel(novels, query)
    }

    /** The row of [novel] as it changes, as a card of a result shows it; [novel] itself if it is gone. */
    fun subscribe(novel: Novel): Flow<Novel> = rows.getNovel.subscribe(novel.url, novel.source).map { it ?: novel }

    /**
     * The first page of [query] on the source [sourceId] as its site gives it, with its default filters; a search
     * that failed or found nothing leaves no answer in the cache of the site, so that the next search asks it again.
     */
    suspend fun searchSite(sourceId: Long, query: String): List<SNovel> {
        val source: CatalogueSource = checkNotNull(registry.get(sourceId)) { "The source $sourceId was removed" }

        return withContext(searches) {
            uncachedUnlessKept(source.siteCache(), List<SNovel>::isNotEmpty) {
                source.getSearchNovel(1, query, source.getFilterList()).novels
            }
        }
    }
}
