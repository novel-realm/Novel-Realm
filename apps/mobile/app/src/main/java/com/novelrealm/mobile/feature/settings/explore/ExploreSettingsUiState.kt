package com.novelrealm.mobile.feature.settings.explore

import com.novelrealm.mobile.core.data.source.definition.ContentRating

/** The [repositories] are those the member added, counted. */
data class ExploreSettingsUiState(
    val hideInLibrary: Boolean = false,
    val repositories: Int = 0,
    val allowedRatings: Set<ContentRating> = ContentRating.entries.toSet(),
    val applyToInstalled: Boolean = true,
)
