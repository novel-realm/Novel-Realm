package com.novelrealm.mobile.feature.settings.downloads

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
data object DownloadSettingsRoute : NavKey

/** [onBack] is null beside the list of the settings on a tablet. */
data class DownloadSettingsNavigation(val onBack: (() -> Unit)?)
