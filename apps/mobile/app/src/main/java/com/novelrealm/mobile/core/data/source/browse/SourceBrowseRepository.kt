package com.novelrealm.mobile.core.data.source.browse

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import com.novelrealm.mobile.core.data.library.favorite.GetFavorites
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novellookup.GetNovel
import com.novelrealm.mobile.core.data.novellookup.NetworkToLocalNovel
import com.novelrealm.mobile.core.data.source.catalogue.CatalogueSource
import com.novelrealm.mobile.core.data.source.filter.FilterList
import com.novelrealm.mobile.core.data.source.index.ExtensionIndexRepository
import com.novelrealm.mobile.core.data.source.online.HttpSource
import com.novelrealm.mobile.core.data.source.registry.SourceRegistry
import com.novelrealm.mobile.core.data.sourcedb.SourceRepository
import com.novelrealm.mobile.core.data.sourcedb.StoredSource
import com.novelrealm.mobile.core.preference.settings.SourcePreferences
import com.novelrealm.mobile.core.preference.store.getAndSet
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.withContext

/** As Mihon's browse: a page holds 25 novels, and Paging asks for the next one before the end shows. */
private const val PAGE_SIZE = 25

/** What a browse reads of the sites: the sources of the added extensions, the index, the preferences of Explorer. */
class BrowsedSites(
    val registry: SourceRegistry,
    val index: ExtensionIndexRepository,
    val preferences: SourcePreferences,
)

/** What a browse reads and writes of the phone's database: the novels a site lists, and the sites stored. */
class BrowsedRows(
    val networkToLocalNovel: NetworkToLocalNovel,
    val getNovel: GetNovel,
    val sourceRepository: SourceRepository,
    val getFavorites: GetFavorites,
)

/**
 * The browse of one source, as Mihon's `BrowseSourceViewModel` reaches it: the source itself, or its stub once its
 * extension is gone, the pages of a listing stored as rows of the phone, each row as it changes, and the source used
 * last, which the list of sources shows first.
 */
class SourceBrowseRepository(
    sites: BrowsedSites,
    private val rows: BrowsedRows,
    private val ioDispatcher: CoroutineDispatcher,
) {
    private val registry = sites.registry
    private val preferences = sites.preferences

    /** The source of [sourceId]; null when no extension the member added gives it. */
    suspend fun source(sourceId: Long): CatalogueSource? = registry.get(sourceId)

    /** The source of [sourceId], waited for until the member adds its extension. */
    suspend fun awaitSource(sourceId: Long): CatalogueSource = registry.sources.mapNotNull { it[sourceId] }.first()

    /** The site stored for [sourceId], a stub once no extension gives it; null when the phone never stored it. */
    suspend fun storedSource(sourceId: Long): StoredSource? = rows.sourceRepository.getSource(sourceId)

    /** Adds the extension of the site [key], as its button in the list of the extensions does. */
    fun addExtension(key: String) = preferences.addedExtensions.getAndSet { it + key }

    fun novels(source: CatalogueSource, listing: SourceListing): Flow<PagingData<Novel>> = Pager(
        PagingConfig(pageSize = PAGE_SIZE),
    ) { SourcePagingSource(source, listing, rows.networkToLocalNovel, ioDispatcher) }.flow

    /** All language variants of a site share one set of library rows. */
    fun favoriteIds(sourceId: Long): Flow<Set<Long>> = flow {
        val family = rows.sourceRepository.familySourceId(sourceId)

        emitAll(rows.getFavorites.subscribe(family))
    }.map { novels -> novels.mapTo(mutableSetOf()) { it.id } }.distinctUntilChanged()

    /** Mihon's getManga.subscribe of a card: the row of [novel] as it changes, [novel] itself if it is gone. */
    fun subscribe(novel: Novel): Flow<Novel> = rows.getNovel.subscribe(novel.url, novel.source).map { it ?: novel }

    fun markUsed(sourceId: Long) = preferences.lastUsedSource.set(sourceId)

    /** The default filters of [source], which a source of a theme builds from the data its site gave, kept on disk. */
    suspend fun filters(source: CatalogueSource): FilterList = withContext(ioDispatcher) { source.getFilterList() }

    /** The address the WebView opens for [source], its home page. */
    fun homeUrl(source: CatalogueSource): String? = (source as? HttpSource)?.getHomeUrl()
}
