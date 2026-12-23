package com.novelrealm.mobile.core.data.source.sources

import com.novelrealm.mobile.core.data.source.catalogue.CatalogueSource
import com.novelrealm.mobile.core.data.source.definition.ContentRating
import com.novelrealm.mobile.core.data.source.registry.SourceRegistry
import com.novelrealm.mobile.core.preference.settings.SourcePreferences

/**
 * What the member keeps of the sources added, one rule for Explorer, the global search and the migration: the
 * languages enabled, the sources not hidden by hand, and the sites whose rating the content filter lets through.
 */
data class SourceFilter(
    private val languages: Set<String>,
    private val hiddenSources: Set<String>,
    private val hiddenRatings: Set<ContentRating>,
) {

    /**
     * Whether [source] of [registry] is there at all, hidden by hand or not: as in Mihon, which loads no extension its
     * content filter leaves out.
     */
    fun offers(source: CatalogueSource, registry: SourceRegistry): Boolean =
        source.lang in languages && registry.siteOf(source.id)?.contentRating !in hiddenRatings

    /** Whether the member hid [source] by hand: Mihon's disabled sources. */
    fun hides(source: CatalogueSource): Boolean = source.id.toString() in hiddenSources

    /** Whether Explorer shows [source] of [registry]. */
    fun shows(source: CatalogueSource, registry: SourceRegistry): Boolean = offers(source, registry) && !hides(source)
}

/** The filter as the member left it. */
fun SourcePreferences.sourceFilter(): SourceFilter =
    SourceFilter(enabledLanguages.get(), disabledSources.get(), hiddenRatings.get())
