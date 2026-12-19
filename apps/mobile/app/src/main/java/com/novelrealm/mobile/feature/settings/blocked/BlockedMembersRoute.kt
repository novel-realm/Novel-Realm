package com.novelrealm.mobile.feature.settings.blocked

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
data class BlockedMembersRoute(val muted: Boolean = false) : NavKey

data class BlockedMembersNavigation(val onBack: () -> Unit, val onProfile: (Long) -> Unit)
