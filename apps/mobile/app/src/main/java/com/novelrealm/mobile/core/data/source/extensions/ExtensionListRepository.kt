// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/domain/extension/interactor/
// GetExtensionsByType.kt and GetExtensionLanguages.kt.
// Modified for Novel Realm: the sites of the index of the app beside the extensions of the repositories, and no
// untrusted group: a site is added or removed at once and has no update, a site this build cannot read is listed as
// unavailable, and a site the member added that left the index stays among the added ones as obsolete, named as it was
// last seen.
package com.novelrealm.mobile.core.data.source.extensions

import com.novelrealm.mobile.core.data.extension.identity.isExtensionName
import com.novelrealm.mobile.core.data.extension.manager.ExtensionManager
import com.novelrealm.mobile.core.data.extension.manager.InstallStep
import com.novelrealm.mobile.core.data.extension.repos.ExtensionRepository
import com.novelrealm.mobile.core.data.extension.repos.RepositoryStore
import com.novelrealm.mobile.core.data.source.definition.ContentRating
import com.novelrealm.mobile.core.data.source.definition.SiteDefinition
import com.novelrealm.mobile.core.data.source.index.ExtensionCatalog
import com.novelrealm.mobile.core.data.source.index.ExtensionIcon
import com.novelrealm.mobile.core.data.source.index.ExtensionIndexRepository
import com.novelrealm.mobile.core.data.source.index.IndexRefresh
import com.novelrealm.mobile.core.data.source.index.UnavailableExtension
import com.novelrealm.mobile.core.data.source.sources.ContentFilter
import com.novelrealm.mobile.core.data.source.sources.SourceLanguages
import com.novelrealm.mobile.core.data.source.sources.contentFilters
import com.novelrealm.mobile.core.preference.settings.SourcePreferences
import com.novelrealm.mobile.core.preference.store.getAndSet
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart

private val byName = compareBy<ExtensionItem, String>(String.CASE_INSENSITIVE_ORDER) { it.name }

/**
 * The extensions the member can add: the sites of the index, added with no install step, and the extensions of the
 * repositories, which the [manager] installs. [computation] is the dispatcher the rows of their list are built on.
 */
class ExtensionListRepository(
    private val index: ExtensionIndexRepository,
    private val repositories: RepositoryStore,
    private val manager: ExtensionManager,
    private val preferences: SourcePreferences,
    val computation: CoroutineDispatcher = Dispatchers.Default,
) {

    private val enabledLanguages: Flow<Set<String>> = preferences.enabledLanguages.changes()

    /** The keys of the extensions the member added, Mihon's installed extensions. */
    val addedExtensions: Flow<Set<String>> =
        combine(preferences.addedExtensions.changes(), manager.loaded.filterNotNull()) { sites, installed ->
            sites + installed.map { it.extension.name }
        }

    /** The installations and the updates that run or failed, by the key of the extension. */
    val steps: StateFlow<Map<String, InstallStep>> = manager.steps

    private val filter: Flow<ExtensionFilter> =
        combine(enabledLanguages, preferences.contentFilters(), ::ExtensionFilter)

    private val sites: Flow<Extensions> =
        combine(filter, preferences.addedExtensions.changes(), index.catalog) { filter, added, catalog ->
            val items = catalog.items(added, filter.content)
            val (mine, others) = items.partition { it.key in added }

            Extensions(added = mine + obsolete(added, items, catalog),
                available = others.filter { it.language in filter.languages })
        }

    private val byKey: Flow<Map<String, ExtensionRepository>> = repositories.repositories
        .onStart { repositories.read() }.filterNotNull().map { all -> all.associateBy { it.key } }

    private val ofRepositories: Flow<Extensions> = combine(manager.listed, manager.loaded.filterNotNull(), byKey,
        filter) { listed, installed, byKey, filter -> RepositoryExtensions(listed, installed, byKey).shown(filter) }

    val extensions: Flow<Extensions> = combine(sites, ofRepositories) { sites, others ->
        val added = (sites.added + others.added).sortedWith(compareBy<ExtensionItem> { !it.obsolete }.then(byName))

        Extensions(others.updates.sortedWith(byName), added, (sites.available + others.available).sortedWith(byName))
    }

    /** Mihon's `GetExtensionLanguages`: the languages of the index and of the repositories, the enabled ones first. */
    val languages: Flow<List<String>> =
        combine(enabledLanguages, index.catalog, manager.listed) { enabled, catalog, listed ->
            (catalog.languages() + listed.map { it.offer.language }).distinct()
                .sortedWith(SourceLanguages.enabledFirst(enabled))
        }

    /** Adds the extension [key], or updates it: a site at once, one of a repository once it is installed. */
    fun add(key: String) {
        if (isExtensionName(key)) manager.install(key) else preferences.addedExtensions.getAndSet { it + key }
    }

    /** Stops the installation or the update of the extension [key]. */
    fun cancel(key: String) = manager.cancel(key)

    suspend fun remove(key: String) {
        if (isExtensionName(key)) manager.uninstall(key) else preferences.addedExtensions.getAndSet { it - key }
    }

    // As Mihon's obsolete extensions: those the member added that the index no longer lists, once an index is read.
    private fun obsolete(added: Set<String>, listed: List<ExtensionItem>, catalog: ExtensionCatalog) =
        if (catalog == ExtensionCatalog.EMPTY) emptyList()
        else (added - listed.map { it.key }.toSet()).map { key ->
            val stub = preferences.extensionStub(key)

            ExtensionItem(key, stub?.name ?: key, stub?.language.orEmpty(), obsolete = true)
        }

    /** Asks the index and every repository again, silently; false when one of them did not answer. */
    suspend fun refresh(): Boolean = coroutineScope {
        val lists = async { repositories.refresh().all { it } }
        val refreshed = index.refresh() != IndexRefresh.FAILED

        lists.await() && refreshed
    }
}

private fun ExtensionCatalog.languages(): List<String> =
    sites.map { it.language } + unavailable.mapNotNull { it.language }

private fun ExtensionCatalog.items(added: Set<String>, content: ContentFilter): List<ExtensionItem> {
    val (mine, others) = sites.partition { it.key in added }

    return mine.map { it.item(icons[it.key], filtered = !content.loads(it.contentRating)) } +
        others.filter { content.offers(it.contentRating) }.map { it.item(icons[it.key], filtered = false) } +
        unavailable.filter { it.language != null }.map { it.item(icons[it.key]) }
}

private fun SiteDefinition.item(icon: ExtensionIcon?, filtered: Boolean) =
    ExtensionItem(key, name, language, baseUrl, adult = contentRating != ContentRating.SAFE, filtered = filtered,
        icon = icon, version = revision.toString())

private fun UnavailableExtension.item(icon: ExtensionIcon?) =
    ExtensionItem(key, name ?: key, language.orEmpty(), unavailable = reason, icon = icon)
