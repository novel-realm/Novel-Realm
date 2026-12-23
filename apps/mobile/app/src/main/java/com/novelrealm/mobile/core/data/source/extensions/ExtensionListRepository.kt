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
// Modified for Novel Realm: the sites of the index of the extensions rather than APKs, so no update or untrusted
// group: a site is added or removed at once, a site this build cannot read is listed as unavailable, and a site the
// member added that left the index stays among the added ones as obsolete, named as it was last seen.
package com.novelrealm.mobile.core.data.source.extensions

import com.novelrealm.mobile.core.data.source.definition.ContentRating
import com.novelrealm.mobile.core.data.source.definition.SiteDefinition
import com.novelrealm.mobile.core.data.source.index.ExtensionCatalog
import com.novelrealm.mobile.core.data.source.index.ExtensionIcon
import com.novelrealm.mobile.core.data.source.index.ExtensionIndexRepository
import com.novelrealm.mobile.core.data.source.index.IndexRefresh
import com.novelrealm.mobile.core.data.source.index.UnavailableExtension
import com.novelrealm.mobile.core.data.source.sources.SourceLanguages
import com.novelrealm.mobile.core.preference.settings.SourcePreferences
import com.novelrealm.mobile.core.preference.store.getAndSet
import com.novelrealm.mobile.core.preference.store.toggle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

private val byName = compareBy<ExtensionItem, String>(String.CASE_INSENSITIVE_ORDER) { it.name }

/** The extensions of the index, which the member adds or removes with no install step. */
class ExtensionListRepository(
    private val index: ExtensionIndexRepository,
    private val preferences: SourcePreferences,
) {

    val enabledLanguages: Flow<Set<String>> = preferences.enabledLanguages.changes()

    /** The keys of the extensions the member added, Mihon's installed extensions. */
    val addedExtensions: Flow<Set<String>> = preferences.addedExtensions.changes()

    val extensions: Flow<Extensions> =
        combine(enabledLanguages, addedExtensions, index.catalog, preferences.hiddenRatings.changes()) {
                languages, added, catalog, hidden ->
            val items = catalog.items(added, hidden)
            val (mine, others) = items.partition { it.key in added }

            Extensions((mine + obsolete(added, items, catalog)).sortedWith(byName),
                others.filter { it.language in languages }.sortedWith(byName))
        }

    /** Mihon's `GetExtensionLanguages`: the languages of the index, the enabled ones first. */
    val languages: Flow<List<String>> = combine(enabledLanguages, index.catalog) { enabled, catalog ->
        catalog.items().map { it.language }.distinct()
            .sortedWith(compareBy<String> { it !in enabled }.then(SourceLanguages.order))
    }

    fun setAdded(key: String, added: Boolean) =
        preferences.addedExtensions.getAndSet { if (added) it + key else it - key }

    fun toggleLanguage(language: String) = preferences.enabledLanguages.toggle(language)

    // As Mihon's obsolete extensions: those the member added that the index no longer lists, once an index is read.
    private fun obsolete(added: Set<String>, listed: List<ExtensionItem>, catalog: ExtensionCatalog) =
        if (catalog == ExtensionCatalog.EMPTY) emptyList()
        else (added - listed.map { it.key }.toSet()).map { key ->
            val stub = preferences.extensionStub(key)

            ExtensionItem(key, stub?.name ?: key, stub?.language.orEmpty(), obsolete = true)
        }

    /** Reads the index again, silently; false when the network failed. */
    suspend fun refresh(): Boolean = index.refresh() != IndexRefresh.FAILED
}

private fun ExtensionCatalog.items(added: Set<String> = emptySet(), hidden: Set<ContentRating> = emptySet()) =
    sites.filter { it.key in added || it.contentRating !in hidden }.map { it.item(icons[it.key]) } +
        unavailable.filter { it.language != null }.map { it.item(icons[it.key]) }

private fun SiteDefinition.item(icon: ExtensionIcon?) =
    ExtensionItem(key, name, language, baseUrl, adult = contentRating != ContentRating.SAFE, icon = icon,
        version = revision)

private fun UnavailableExtension.item(icon: ExtensionIcon?) =
    ExtensionItem(key, name ?: key, language.orEmpty(), unavailable = reason, icon = icon)
