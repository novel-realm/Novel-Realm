package com.novelrealm.mobile.feature.account.security

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
data object AccountRoute : NavKey

/**
 * [onBack] is null beside the list of the settings on a tablet; [onAccountDeleted] runs once the account is gone, and
 * [onLogout] once the sign-out began, whose end brings the sign-in screen.
 */
data class AccountNavigation(
    val onBack: (() -> Unit)?,
    val onAccountDeleted: () -> Unit,
    val onLogout: () -> Unit,
    val onEditProfile: () -> Unit,
)
