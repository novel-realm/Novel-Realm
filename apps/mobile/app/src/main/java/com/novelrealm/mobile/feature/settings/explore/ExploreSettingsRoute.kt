package com.novelrealm.mobile.feature.settings.explore

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
data object ExploreSettingsRoute : NavKey

/** [onBack] is null beside the list of the settings on a tablet. */
data class ExploreSettingsNavigation(val onBack: (() -> Unit)?, val onRepositories: () -> Unit)
