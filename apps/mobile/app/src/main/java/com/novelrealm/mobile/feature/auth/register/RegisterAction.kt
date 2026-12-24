package com.novelrealm.mobile.feature.auth.register

import com.novelrealm.mobile.feature.auth.form.AuthField

sealed interface RegisterAction {

    data class Submit(val pseudo: String, val email: String, val password: String) : RegisterAction

    data class Edit(val field: AuthField) : RegisterAction

    data object OpenLogin : RegisterAction

    data object Back : RegisterAction
}
