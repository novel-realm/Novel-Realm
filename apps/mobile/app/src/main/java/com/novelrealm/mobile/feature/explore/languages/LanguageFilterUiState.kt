package com.novelrealm.mobile.feature.explore.languages

import com.novelrealm.mobile.core.data.source.definition.ContentRating
import com.novelrealm.mobile.core.data.source.sources.ExtensionSource

data class LanguageFilterUiState(
    val sources: Boolean = false,
    val isLoading: Boolean = true,
    val groups: List<LanguageGroup> = emptyList(),
    val hiddenRatings: Set<ContentRating> = emptySet(),
    val hideInLibraryItems: Boolean = false,
    val repositories: Int = 0,
)

/** A language and whether Explorer shows it; under an enabled language, its sources and whether each is shown. */
data class LanguageGroup(val language: String, val enabled: Boolean, val sources: List<ExtensionSource> = emptyList())

internal fun sourceGroups(byLanguage: Map<String, List<ExtensionSource>>, enabled: Set<String>) =
    byLanguage.map { (language, sources) ->
        val shown = language in enabled

        LanguageGroup(language, shown, if (shown) sources else emptyList())
    }

internal fun languageGroups(languages: List<String>, enabled: Set<String>) =
    languages.map { LanguageGroup(it, it in enabled) }
