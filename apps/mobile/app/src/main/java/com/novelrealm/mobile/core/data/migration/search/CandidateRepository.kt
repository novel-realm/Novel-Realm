// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/mihon/feature/migration/list/MigrationListViewModel.kt
// (searchSource, useMangaForMigration).
// Modified for Novel Realm: the novel migrated is known by the site key and the address of its edition, and its
// alternative titles are read from its source on the device before the search; a match is stored through
// NetworkToLocalNovel, then its details and its chapters are read into the phone's database, as Mihon's
// updateMangaFromRemote does, the details too so that the match shows the site's cover and titles.
package com.novelrealm.mobile.core.data.migration.search

import com.novelrealm.mobile.core.data.chapterlookup.GetChapterSummaryByNovelId
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novelchange.RemoteFetch
import com.novelrealm.mobile.core.data.novelchange.UpdateNovelFromRemote
import com.novelrealm.mobile.core.data.novellookup.NetworkToLocalNovel
import com.novelrealm.mobile.core.data.novellookup.toDomainNovel
import com.novelrealm.mobile.core.data.novelsource.NovelSite
import com.novelrealm.mobile.core.data.sheetreport.addressOf
import com.novelrealm.mobile.core.data.source.browse.BrowsedSites
import com.novelrealm.mobile.core.data.source.catalogue.CatalogueSource
import com.novelrealm.mobile.core.data.source.catalogue.getNovelDetails
import com.novelrealm.mobile.core.data.source.catalogue.sourceResult
import com.novelrealm.mobile.core.data.source.globalsearch.GlobalSearchRepository
import com.novelrealm.mobile.core.data.source.novel.SNovel
import com.novelrealm.mobile.core.data.source.sources.SourceEntry
import com.novelrealm.mobile.core.data.source.sources.sourceFilter
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** A source a migration may search, and whether the member hid it from Explorer: Mihon's disabled sources. */
data class TargetSource(val entry: SourceEntry, val hidden: Boolean)

/** A novel of the library on its way to another source: its title, and the site and address of its edition. */
data class MigratedNovel(val novelId: Long, val title: String, val siteKey: String, val address: String)

/** How a target source is searched: Mihon's deep search, and the words the member added to every query. */
data class CandidateSearch(val deep: Boolean, val extraQuery: String?)

/**
 * A novel of a target source that may take the place of the one migrated, as a row of the phone: how many chapters
 * its source lists, and the highest number among them, null when the source numbers none.
 */
data class Candidate(
    val sourceId: Long,
    val sourceName: String,
    val novel: Novel,
    val chapterCount: Long,
    val latestNumber: Double?,
)

/**
 * What a match is stored and read with: Mihon's networkToLocalManga, updateMangaFromRemote and chapter summary, and
 * the site of a row of the phone.
 */
class CandidateRows(
    val networkToLocalNovel: NetworkToLocalNovel,
    val updateNovelFromRemote: UpdateNovelFromRemote,
    val getChapterSummary: GetChapterSummaryByNovelId,
    val siteOf: suspend (Novel) -> NovelSite,
)

/**
 * The search of the target sources of a migration, on the device: the sources a migration may search, the titles of
 * the novel, the smart search of one source, and the details and chapters of what it found, as Mihon reads them
 * before showing a match.
 */
class CandidateRepository(
    sites: BrowsedSites,
    /** The search of one source, which the manual search shares with the global search, as in Mihon. */
    val globalSearch: GlobalSearchRepository,
    private val rows: CandidateRows,
    private val ioDispatcher: CoroutineDispatcher,
) {
    private val registry = sites.registry
    private val index = sites.index
    private val preferences = sites.preferences

    /**
     * Mihon's sources of a migration: those of the added extensions in the enabled languages that the content filter
     * lets through, those hidden by hand included, each marked pinned or hidden, once the index is read.
     */
    suspend fun targetSources(): List<TargetSource> {
        val filter = preferences.sourceFilter()
        val pinned = preferences.pinnedSources.get()

        return registry.getCatalogueSources().filter { filter.offers(it, registry) }.map { source ->
            val entry = SourceEntry(source.id, source.name, source.lang, source.supportsLatest,
                pinned = source.id.toString() in pinned, icon = registry.iconOf(source.id))

            TargetSource(entry, hidden = filter.hides(source))
        }
    }

    /** The sources a migration searches, by hand or not: the targets the member chose last, in their order. */
    suspend fun chosenSources(): List<SourceEntry> {
        val chosen = preferences.migrationSources.get()

        return targetSources().map { it.entry }.filter { it.id in chosen }.sortedBy { chosen.indexOf(it.id) }
    }

    /** The name of the site or of the extension [key], the key itself when nothing at hand names it. */
    suspend fun siteName(key: String): String =
        index.current().sites.firstOrNull { it.key == key }?.name ?: registry.ofSite(key)?.name ?: key

    /**
     * The title of [novel] and the alternative titles its source lists, read from the site of its edition whether the
     * member added that extension or not; the title alone when no source reads the site or the site fails.
     */
    suspend fun titlesOf(novel: MigratedNovel): List<String> {
        val details = registry.ofSite(novel.siteKey)?.let { site ->
            sourceResult { withContext(ioDispatcher) { site.getNovelDetails(SNovel(novel.address, novel.title)) } }
                .getOrNull()
        }

        return (listOf(novel.title) + details?.altTitles.orEmpty()).map(String::trim).filter(String::isNotEmpty)
            .distinct()
    }

    /**
     * The novel of the source [sourceId] that stands for [novel], searched by its [titles]; null when the source finds
     * none, fails, or finds the very edition migrated.
     */
    suspend fun search(novel: MigratedNovel, titles: List<String>, sourceId: Long, mode: CandidateSearch): Candidate? {
        val engine = SmartSearchEngine(mode.extraQuery, ioDispatcher)
        val action: SearchAction = { query -> globalSearch.searchSite(sourceId, query) }
        val found = sourceResult {
            if (mode.deep) engine.deepSearch(action, titles) else engine.regularSearch(action, titles)
        }.getOrNull() ?: return null

        return if (isEdition(novel, sourceId, found.url)) null else registry.get(sourceId)?.let { source ->
            candidate(source, rows.networkToLocalNovel(found.toDomainNovel(sourceId)))
        }
    }

    // A novel is known by the key of the family of its site, which the language variants of the site share, or by a
    // name its extension had
    private suspend fun isEdition(novel: MigratedNovel, sourceId: Long, address: String): Boolean {
        val key = novel.siteKey
        val sameSite = registry.cardOf(sourceId)?.family == key || registry.ofSite(key)?.id == sourceId

        return sameSite && addressOf(key, address) == addressOf(key, novel.address)
    }

    /**
     * Mihon's useMangaForMigration: the row [novel] the member picked, with its details and its chapters read from its
     * site when it answers; null when no source reads its site.
     */
    suspend fun candidate(novel: Novel): Candidate? = rows.siteOf(novel).source?.let { candidate(it, novel) }

    private suspend fun candidate(source: CatalogueSource, local: Novel): Candidate {
        val fetch = RemoteFetch(local, source, fetchDetails = true, fetchChapters = true)
        val stored = sourceResult { withContext(ioDispatcher) { rows.updateNovelFromRemote(fetch).novel } }
            .getOrDefault(local)
        val summary = rows.getChapterSummary.await(stored.id)

        return Candidate(source.id, source.name, stored, summary.chapterCount, summary.latestChapterNumber)
    }
}
