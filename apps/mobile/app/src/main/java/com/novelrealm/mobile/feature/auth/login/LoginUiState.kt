package com.novelrealm.mobile.feature.auth.login

import com.novelrealm.mobile.R
import com.novelrealm.mobile.feature.auth.form.AuthError
import com.novelrealm.mobile.feature.auth.form.AuthField
import com.novelrealm.mobile.feature.auth.form.AuthFormState
import com.novelrealm.mobile.core.designsystem.text.UiText

/**
 * [sessionExpired] is true when the last session ended without a sign-out, so that the screen can say why, and
 * [accountDeleted] when the account itself was deleted, here or elsewhere.
 */
data class LoginUiState(
    override val isSubmitting: Boolean = false,
    override val error: UiText? = null,
    val sessionExpired: Boolean = false,
    override val errorField: AuthField? = null,
    override val fieldErrors: Map<AuthField, UiText> = emptyMap(),
    val accountDeleted: Boolean = false,
) : AuthFormState {

    override val showsExpiryNotice: Boolean get() = sessionExpired && error == null

    override val expiryNotice: Int
        get() = if (accountDeleted) R.string.error_api_account_deleted else R.string.error_session_expired_message
}

internal fun LoginUiState.failed(issue: AuthError): LoginUiState =
    copy(isSubmitting = false, error = issue.message, errorField = issue.field, fieldErrors = issue.fieldErrors)

internal fun LoginUiState.clearError(submitting: Boolean = false): LoginUiState =
    copy(isSubmitting = submitting, error = null, errorField = null, fieldErrors = emptyMap())
