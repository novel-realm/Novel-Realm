package com.novelrealm.mobile.feature.settings.storage

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
data object StorageSettingsRoute : NavKey

/** [onBack] is null beside the list of the settings on a tablet. */
data class StorageSettingsNavigation(val onBack: (() -> Unit)?, val onNovel: (Long) -> Unit)
