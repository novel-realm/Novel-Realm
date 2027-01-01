package com.novelrealm.mobile.feature.settings.explore

import com.novelrealm.mobile.core.data.source.definition.ContentRating

sealed interface ExploreSettingsAction {
    data class HideInLibrary(val on: Boolean) : ExploreSettingsAction
    data class AllowRatings(val ratings: Set<ContentRating>) : ExploreSettingsAction
    data class ApplyToInstalled(val on: Boolean) : ExploreSettingsAction
}
