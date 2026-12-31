package com.novelrealm.mobile.feature.settings.privacy

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
data object PrivacyRoute : NavKey

@Serializable
data class SharedShelvesRoute(val enableSharing: Boolean) : NavKey

@Serializable
data object ProfileVisibilityRoute : NavKey

data class ProfileVisibilityNavigation(val onBack: () -> Unit, val onPreview: (Long) -> Unit,
    val onShelves: (Boolean) -> Unit)

data class PrivacyNavigation(val onBack: (() -> Unit)?, val onVisibility: () -> Unit,
    val onBlocked: () -> Unit, val onMuted: () -> Unit, val onMessages: () -> Unit)

data class SharedShelvesNavigation(val onBack: () -> Unit, val draft: LongArray?, val onApply: (List<Long>) -> Unit)
