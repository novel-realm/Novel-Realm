package com.novelrealm.mobile.feature.explore.languages

import com.novelrealm.mobile.core.data.source.definition.ContentRating
import com.novelrealm.mobile.core.data.source.sources.SourceEntry

data class LanguageFilterUiState(
    val sources: Boolean = false,
    val isLoading: Boolean = true,
    val groups: List<LanguageGroup> = emptyList(),
    val hiddenRatings: Set<ContentRating> = emptySet(),
    val hideInLibraryItems: Boolean = false,
    val repositories: Int = 0,
)

/** A language and whether Explorer shows it; under an enabled language, its sources and whether each is shown. */
data class LanguageGroup(val language: String, val enabled: Boolean, val sources: List<LanguageSource> = emptyList())

data class LanguageSource(val source: SourceEntry, val shown: Boolean)

internal fun sourceGroups(byLanguage: Map<String, List<SourceEntry>>, enabled: Set<String>, hidden: Set<String>) =
    byLanguage.map { (language, sources) ->
        val shown = language in enabled
        val rows = if (shown) sources.map { LanguageSource(it, it.id.toString() !in hidden) } else emptyList()

        LanguageGroup(language, shown, rows)
    }

internal fun languageGroups(languages: List<String>, enabled: Set<String>) =
    languages.map { LanguageGroup(it, it in enabled) }
