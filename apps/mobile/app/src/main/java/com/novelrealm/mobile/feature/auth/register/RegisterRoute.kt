package com.novelrealm.mobile.feature.auth.register

import kotlinx.serialization.Serializable

@Serializable
data object RegisterRoute

data class RegisterNavigation(val onOpenLogin: () -> Unit, val onBack: () -> Unit)
