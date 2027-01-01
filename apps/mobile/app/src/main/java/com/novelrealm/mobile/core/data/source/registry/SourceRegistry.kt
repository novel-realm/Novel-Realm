// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/source/AndroidSourceManager.kt and
// domain/src/main/java/tachiyomi/domain/source/service/SourceManager.kt.
// Modified for Novel Realm: two providers, the sites the app reads itself and the extensions of the repositories, and
// what the app knows of each source beside itself.
package com.novelrealm.mobile.core.data.source.registry

import com.novelrealm.mobile.core.data.extension.identity.isExtensionName
import com.novelrealm.mobile.core.data.source.catalogue.CatalogueSource
import com.novelrealm.mobile.core.data.source.index.ExtensionCatalog
import com.novelrealm.mobile.core.data.source.online.HttpSource
import com.novelrealm.mobile.core.data.source.siteicon.SiteIcon
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn

/**
 * Mihon's source manager: every source the member can read, by id, whatever provides it. The rest of the app asks here
 * and never where a source comes from. As in Mihon, a source asked for waits for the extensions to load.
 */
class SourceRegistry(
    private val sites: SiteSources,
    private val extensions: ExtensionSources,
    catalog: StateFlow<ExtensionCatalog>,
    scope: CoroutineScope,
) {
    val sources: StateFlow<Map<Long, CatalogueSource>> =
        combine(sites.sources, extensions.sources) { ofSites, ofExtensions -> ofSites + ofExtensions }
            .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    /**
     * The logo of each source by its id: a logo of a site downloaded after its site file changes no source, so it comes
     * apart from [sources].
     */
    val icons: Flow<Map<Long, SiteIcon>> = combine(sources, catalog) { added, _ ->
        added.keys.mapNotNull { id -> iconOf(id)?.let { id to it } }.toMap()
    }.distinctUntilChanged()

    /** The logo of each site of the app and of each extension installed, by its key or a name it had. */
    val logos: Flow<Map<String, SiteIcon>> =
        combine(catalog, extensions.logos) { latest, installed -> latest.icons + installed }

    /** Every source the phone knows, for the rows of the database; nothing before both providers were read. */
    val rows: Flow<List<SourceRow>> = combine(catalog, extensions.rows) { latest, installed ->
        latest.rows().takeIf { it.isNotEmpty() }?.plus(installed).orEmpty()
    }

    suspend fun get(sourceId: Long): CatalogueSource? = sites.get(sourceId) ?: extensions.get(sourceId)

    suspend fun getCatalogueSources(): List<CatalogueSource> = sites.getCatalogueSources() + extensions.all()

    /** The source of the site or the extension [key]; that of a site even if the member did not add it. */
    suspend fun ofSite(key: String): CatalogueSource? =
        if (isExtensionName(key)) extensions.get(HttpSource.generateId(key)) else sites.ofSite(key)

    /**
     * The source of a novel stored under [sourceId]: that of the extension the member added, else that of the site
     * [siteKey] of its family, which a novel of the library reads without its extension.
     */
    suspend fun ofNovel(sourceId: Long, siteKey: String?): CatalogueSource? =
        get(sourceId) ?: siteKey?.let { ofSite(it) }

    fun getOnlineSources(): List<HttpSource> = sources.value.values.filterIsInstance<HttpSource>()

    /** What the app knows of the source [sourceId] beside itself, null when no extension at hand gives it. */
    fun cardOf(sourceId: Long): SourceCard? = sites.cardOf(sourceId) ?: extensions.cardOf(sourceId)

    /** Whether the source [key] is a server of the reader, whose novels stay out of the community. */
    fun isPersonal(key: String): Boolean = isExtensionName(key) && extensions.isPersonal(key)

    fun iconOf(sourceId: Long): SiteIcon? = cardOf(sourceId)?.icon

    /** As [ofSite], from what is at hand alone: null before the providers were read, for a caller that cannot wait. */
    fun sourceOfSite(key: String): CatalogueSource? =
        if (isExtensionName(key)) extensions.atHand(HttpSource.generateId(key)) else sites.sourceOfSite(key)
}
