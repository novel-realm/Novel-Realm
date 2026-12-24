package com.novelrealm.mobile.feature.auth.login

import com.novelrealm.mobile.feature.auth.form.AuthField

sealed interface LoginAction {

    data class Submit(val email: String, val password: String) : LoginAction

    data class Edit(val field: AuthField) : LoginAction

    data object OpenRegister : LoginAction

    data object Back : LoginAction
}
