package com.novelrealm.mobile.feature.auth.form

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.HTTP_TOO_MANY_REQUESTS
import com.novelrealm.mobile.core.ui.error.catalogueText
import com.novelrealm.mobile.core.ui.error.fieldText
import com.novelrealm.mobile.core.ui.error.toUiText
import java.net.HttpURLConnection.HTTP_BAD_REQUEST
import java.net.HttpURLConnection.HTTP_CONFLICT
import java.net.HttpURLConnection.HTTP_UNAUTHORIZED

internal fun ApiResult.Error.authError(): AuthError {
    val fields = AuthField.entries.mapNotNull { field ->
        fieldText(field.name.lowercase())?.let { field to it }
    }.toMap()

    if (fields.isNotEmpty()) return AuthError(null, fields.keys.first(), fields)

    return catalogueText()?.let { AuthError(it, authField(reason)) } ?: legacyAuthError()
}

private fun authField(reason: String?): AuthField? = when (reason) {
    "PSEUDO_TAKEN", "PSEUDO_REQUIRED", "PSEUDO_LENGTH", "PSEUDO_IS_PASSWORD" -> AuthField.Pseudo
    "EMAIL_TAKEN", "EMAIL_REQUIRED", "EMAIL_INVALID", "EMAIL_LENGTH" -> AuthField.Email
    "INVALID_CREDENTIALS", "PASSWORD_REQUIRED", "PASSWORD_TOO_SHORT", "PASSWORD_TOO_LONG" -> AuthField.Password
    else -> null
}

private fun ApiResult.Error.legacyAuthError(): AuthError = when (code) {
    HTTP_UNAUTHORIZED -> AuthError(UiText.Resource(R.string.auth_email_or_password_error), AuthField.Password)
    HTTP_BAD_REQUEST -> invalidEmail()
    HTTP_CONFLICT -> AuthError(UiText.Resource(R.string.auth_email_taken_error), AuthField.Email)
    HTTP_TOO_MANY_REQUESTS -> AuthError(message.takeIf(String::isNotBlank)?.let(UiText::Raw)
        ?: UiText.Resource(R.string.auth_too_many_attempts_error))
    else -> AuthError(toUiText())
}
