package com.novelrealm.mobile.feature.inbox.overview

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
data object InboxRoute : NavKey

data class InboxNavigation(
    val onBack: () -> Unit,
    val onOpen: (InboxAction.Open) -> Unit,
    val onOpenMember: (Long) -> Unit,
)
