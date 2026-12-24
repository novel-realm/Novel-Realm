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

/** What each field lacks, all of them at once, or null when the form can be sent: [pseudo] is null for a sign-in. */
internal fun credentialError(email: String, password: String, pseudo: String? = null): AuthError? {
    val issues = listOfNotNull(
        pseudo?.let { pseudoIssue(it.trim(), password.trim()) }?.let { AuthField.Pseudo to it },
        emailIssue(email.trim())?.let { AuthField.Email to it },
        passwordIssue(password, registering = pseudo != null)?.let { AuthField.Password to it },
    )

    val first = issues.firstOrNull()?.first ?: return null

    return AuthError(null, first, issues.associate { (field, hint) -> field to UiText.Resource(hint) })
}

@StringRes
private fun pseudoIssue(pseudo: String, password: String): Int? = when {
    pseudo.length !in PSEUDO_LENGTH -> R.string.auth_username_hint
    pseudo.equals(password, ignoreCase = true) -> R.string.error_api_pseudo_is_password
    else -> null
}

@StringRes
private fun emailIssue(email: String): Int? = when {
    email.isEmpty() -> R.string.auth_email_hint
    !plausibleEmail(email) -> R.string.auth_email_invalid_hint
    else -> null
}

@StringRes
private fun passwordIssue(password: String, registering: Boolean): Int? = when {
    registering && password.length < MINIMUM_PASSWORD_LENGTH -> R.string.auth_password_minimum_hint
    password.isBlank() -> R.string.auth_password_hint
    registering && password.encodeToByteArray().size > MAXIMUM_PASSWORD_BYTES -> R.string.auth_password_too_long_hint
    else -> null
}

// The server validates quoted local parts and international domains.
private fun plausibleEmail(email: String): Boolean {
    val separator = email.lastIndexOf('@')

    return separator > 0 && separator < email.lastIndex && email.substring(separator + 1).none(Char::isWhitespace)
}

internal fun invalidEmail() = AuthError(UiText.Resource(R.string.auth_email_invalid_hint), AuthField.Email)
