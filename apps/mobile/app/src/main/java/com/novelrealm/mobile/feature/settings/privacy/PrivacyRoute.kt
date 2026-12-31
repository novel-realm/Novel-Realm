package com.novelrealm.mobile.feature.settings.privacy

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
data object PrivacyRoute : NavKey

@Serializable
data class SharedShelvesRoute(val enableSharing: Boolean) : NavKey

/**
 * [onBack] is null beside the list of the settings on a tablet; [onCustomize] opens the editor of the profile and
 * [onBlocked] and [onMuted] open the two independent member lists.
 */
data class PrivacyNavigation(val onBack: (() -> Unit)?, val onPreview: (Long) -> Unit, val onCustomize: () -> Unit,
    val onBlocked: () -> Unit, val onMuted: () -> Unit, val onMessages: () -> Unit)

data class SharedShelvesNavigation(val onBack: () -> Unit, val draft: LongArray?, val onApply: (List<Long>) -> Unit)
