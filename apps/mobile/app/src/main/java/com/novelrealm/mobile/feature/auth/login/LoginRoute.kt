package com.novelrealm.mobile.feature.auth.login

import kotlinx.serialization.Serializable

@Serializable
data object LoginRoute

data class LoginNavigation(val onOpenRegister: () -> Unit, val onBack: () -> Unit)
