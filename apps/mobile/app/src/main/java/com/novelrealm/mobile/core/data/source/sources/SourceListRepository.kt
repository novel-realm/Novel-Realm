// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/domain/source/interactor/GetEnabledSources.kt,
// GetLanguagesWithSources.kt, ToggleSource.kt, ToggleSourcePin.kt and ToggleLanguage.kt, and
// app/src/main/java/eu/kanade/domain/extension/interactor/GetExtensionSources.kt.
// Modified for Novel Realm: one repository over the registry of the added extensions, with no stub sources; the
// sources of an extension are those built from its site file.
package com.novelrealm.mobile.core.data.source.sources

import com.novelrealm.mobile.core.data.source.catalogue.CatalogueSource
import com.novelrealm.mobile.core.data.source.definition.ContentRating
import com.novelrealm.mobile.core.data.source.registry.SourceRegistry
import com.novelrealm.mobile.core.data.source.setting.ConfigurableSource
import com.novelrealm.mobile.core.data.source.siteicon.SiteIcon
import com.novelrealm.mobile.core.preference.settings.SourcePreferences
import com.novelrealm.mobile.core.preference.store.getAndSet
import com.novelrealm.mobile.core.preference.store.toggle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** The sources of the extensions the member added, and the choices that filter them: languages, pins, hidden ones. */
class SourceListRepository(private val registry: SourceRegistry, private val preferences: SourcePreferences) {

    private val sources: Flow<List<Pair<CatalogueSource, SiteIcon?>>> =
        combine(registry.sources, registry.icons) { sources, icons -> sources.values.map { it to icons[it.id] } }

    val hiddenRatings: Flow<Set<ContentRating>> = preferences.hiddenRatings.changes()

    val hideInLibraryItems: Flow<Boolean> = preferences.hideInLibraryItems.changes()

    private val filter: Flow<SourceFilter> = combine(preferences.enabledLanguages.changes(),
        preferences.disabledSources.changes(), hiddenRatings, ::SourceFilter)

    /**
     * Mihon's `GetEnabledSources`: the sources of the enabled languages that are not hidden, by name, and the one used
     * last a second time, marked, to head the list.
     */
    val enabledSources: Flow<List<SourceEntry>> = combine(
        preferences.pinnedSources.changes(),
        preferences.lastUsedSource.changes(),
        filter,
        sources,
    ) { pinned, lastUsed, filter, sources ->
        sources.filter { (source, _) -> filter.shows(source, registry) }
            .map { (source, icon) -> source.entry(pinned, icon) }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
            .flatMap { listOfNotNull(it, it.copy(usedLast = true).takeIf { _ -> it.id == lastUsed }) }
    }.distinctUntilChanged()

    /**
     * Mihon's `GetLanguagesWithSources`: every source by language, the enabled languages first, the hidden sources
     * last in theirs.
     */
    val languagesWithSources: Flow<Map<String, List<SourceEntry>>> = combine(
        preferences.enabledLanguages.changes(),
        preferences.disabledSources.changes(),
        sources,
    ) { languages, hidden, sources ->
        sources.map { (source, icon) -> source.entry(emptySet(), icon) }
            .sortedWith(compareBy<SourceEntry> { it.id.toString() in hidden }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name })
            .groupBy { it.lang }
            .toSortedMap(compareBy<String> { it !in languages }.then(SourceLanguages.order))
    }.distinctUntilChanged()

    /** Whether an added extension gives a source, shown or not: when none shows, the filter hides them all. */
    val hasSources: Flow<Boolean> = registry.sources.map { it.isNotEmpty() }.distinctUntilChanged()

    val enabledLanguages: Flow<Set<String>> = preferences.enabledLanguages.changes()

    val hiddenSources: Flow<Set<String>> = preferences.disabledSources.changes()

    /**
     * Mihon's `GetExtensionSources`: the sources built from the site file of the extension [key], each with whether
     * the Sources tab shows it, the switch of the details of the extension.
     */
    fun sourcesOf(key: String): Flow<List<ExtensionSource>> =
        combine(preferences.disabledSources.changes(), sources) { hidden, sources ->
            sources.filter { (source, _) -> registry.cardOf(source.id)?.key == key }
                .map { (source, icon) ->
                    ExtensionSource(source.entry(emptySet(), icon), enabled = source.id.toString() !in hidden,
                        configurable = source is ConfigurableSource)
                }
        }.distinctUntilChanged()

    /** The source [sourceId] when it has settings of its own, null when it has none or is no longer there. */
    suspend fun configurable(sourceId: Long): ConfigurableSource? = registry.get(sourceId) as? ConfigurableSource

    /** Mihon's « Enable all » and « Disable all » of an extension: shows or hides each of [sourceIds]. */
    fun setShown(sourceIds: List<Long>, shown: Boolean) {
        val ids = sourceIds.map(Long::toString).toSet()

        preferences.disabledSources.getAndSet { if (shown) it - ids else it + ids }
    }

    fun toggleRating(rating: ContentRating) = preferences.hiddenRatings.toggle(rating)

    fun toggleHideInLibrary() = preferences.hideInLibraryItems.toggle()

    fun togglePin(sourceId: Long) = preferences.pinnedSources.toggle(sourceId.toString())

    fun toggleHidden(sourceId: Long) = preferences.disabledSources.toggle(sourceId.toString())

    fun toggleLanguage(language: String) = preferences.enabledLanguages.toggle(language)
}

private fun CatalogueSource.entry(pinned: Set<String>, icon: SiteIcon?) =
    SourceEntry(id, name, lang, supportsLatest, pinned = id.toString() in pinned, icon = icon)
