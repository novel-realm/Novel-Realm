package com.novelrealm.mobile.feature.auth.form

import androidx.annotation.StringRes
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.account.PSEUDO_LENGTH
import com.novelrealm.mobile.core.designsystem.text.UiText

enum class AuthField(@StringRes val label: Int) {
    Pseudo(R.string.auth_username_label), Email(R.string.auth_email_label), Password(R.string.auth_password_label),
}

internal data class AuthError(val message: UiText?, val field: AuthField? = null,
    val fieldErrors: Map<AuthField, UiText> = emptyMap())

private const val MINIMUM_PASSWORD_LENGTH = 8

// The API refuses a new password over the 72 bytes bcrypt hashes; the sign-in itself keeps no limit.
private const val MAXIMUM_PASSWORD_BYTES = 72

internal fun credentialError(email: String, password: String, pseudo: String? = null): AuthError? = when {
    pseudo != null && pseudo.trim().length !in PSEUDO_LENGTH ->
        AuthError(UiText.Resource(R.string.auth_username_hint), AuthField.Pseudo)
    email.isBlank() -> AuthError(UiText.Resource(R.string.auth_email_hint), AuthField.Email)
    !plausibleEmail(email.trim()) -> invalidEmail()
    password.isBlank() -> AuthError(UiText.Resource(R.string.auth_password_hint), AuthField.Password)
    pseudo != null && password.length < MINIMUM_PASSWORD_LENGTH ->
        AuthError(UiText.Resource(R.string.auth_password_minimum_hint), AuthField.Password)
    pseudo != null && pseudo.trim().equals(password.trim(), ignoreCase = true) ->
        AuthError(UiText.Resource(R.string.error_api_pseudo_is_password), AuthField.Pseudo)
    pseudo != null && password.encodeToByteArray().size > MAXIMUM_PASSWORD_BYTES ->
        AuthError(UiText.Resource(R.string.auth_password_too_long_hint), AuthField.Password)
    else -> null
}

// The server validates quoted local parts and international domains.
private fun plausibleEmail(email: String): Boolean {
    val separator = email.lastIndexOf('@')

    return separator > 0 && separator < email.lastIndex && email.substring(separator + 1).none(Char::isWhitespace)
}

internal fun invalidEmail() = AuthError(UiText.Resource(R.string.auth_email_invalid_hint), AuthField.Email)
