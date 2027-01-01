package com.novelrealm.mobile.core.data.novelsource

import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.source.catalogue.CatalogueSource
import com.novelrealm.mobile.core.data.source.registry.SourceRegistry
import com.novelrealm.mobile.core.data.sourcedb.SourceRepository
import com.novelrealm.mobile.core.data.sourcedb.StoredSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * The site a novel of the phone reads from: the row of its source's family ([stored]), and the [source] built from the
 * site file or given by its extension, null for Mihon's stub source, whose novel opens with its rows but fetches
 * nothing. A [personal] one is a server of the reader, whose novels the community never hears of.
 */
data class NovelSite(val stored: StoredSource?, val source: CatalogueSource?, val personal: Boolean = false) {
    val stub: Boolean get() = source == null

    /** The name the screens show: the source's, else the one its row kept, else its key. */
    val name: String? get() = source?.name ?: stored?.name?.ifBlank { null } ?: stored?.key
}

/**
 * Finds the source of a novel, as Mihon's source manager gives a manga's: the novel is stored under its family's
 * source, whose key is that of the family's first site. A novel whose site the index no longer lists, or whose
 * extension is not on the phone, counts as a stub.
 */
class NovelSources(private val sources: SourceRepository, private val registry: SourceRegistry) {

    suspend fun of(novel: Novel): NovelSite {
        val stored = sources.getSource(novel.source)
        val source = registry.ofNovel(novel.source, stored?.key)

        return NovelSite(stored, source, stored != null && registry.isPersonal(stored.key))
    }

    /** The site of [novel], again each time the extension that reads it comes, changes or leaves. */
    fun follow(novel: Novel): Flow<NovelSite> =
        combine(sources.subscribe(novel.source), registry.sources) { _, _ -> of(novel) }.distinctUntilChanged()
}
