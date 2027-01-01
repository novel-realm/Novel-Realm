package com.novelrealm.mobile.feature.explore.sourcesettings

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** The settings the source [sourceId] of an extension declares, as Mihon's `SourcePreferencesRoute`. */
@Serializable
data class SourceSettingsRoute(val sourceId: Long) : NavKey

data class SourceSettingsNavigation(val onBack: () -> Unit)
