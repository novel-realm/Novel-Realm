package com.novelrealm.mobile.feature.account.security

import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.designsystem.text.UiText

internal const val PASSWORD_MIN_LENGTH = 8

// The API refuses a new password over the 72 bytes bcrypt hashes.
private const val PASSWORD_MAX_BYTES = 72

data class PasswordForm(
    val currentPassword: String = "",
    val newPassword: String = "",
    val confirmation: String = "",
) {

    val isNewPasswordTooShort: Boolean get() = newPassword.isNotEmpty() && newPassword.length < PASSWORD_MIN_LENGTH

    val isNewPasswordTooLong: Boolean get() = newPassword.encodeToByteArray().size > PASSWORD_MAX_BYTES

    val isConfirmationMismatched: Boolean get() = confirmation.isNotEmpty() && confirmation != newPassword

    val isComplete: Boolean
        get() = currentPassword.isNotBlank() && newPassword.length >= PASSWORD_MIN_LENGTH && !isNewPasswordTooLong &&
            confirmation == newPassword
}

/**
 * [pseudo] is what the user types again to confirm the deletion of the account; [aloneOnPhone], no other account has
 * data on this phone, whose downloads and sessions of the sites go with the account.
 */
data class AccountUiState(
    val pseudo: String = "",
    val isGoogleAccount: Boolean = false,
    val passwordForm: PasswordForm = PasswordForm(),
    val isChangingPassword: Boolean = false,
    val passwordError: UiText? = null,
    val passwordChanged: Boolean = false,
    val aloneOnPhone: Boolean = false,
    val isDeleting: Boolean = false,
    val deleteError: UiText? = null,
    val accountDeleted: Boolean = false,
    val email: String? = null,
    val loadError: ApiResult.Error? = null,
    val newPasswordError: UiText? = null,
) {

    val canChangePassword: Boolean get() = passwordForm.isComplete && !isChangingPassword
}

internal fun AccountUiState.withPasswordForm(form: PasswordForm): AccountUiState =
    copy(passwordForm = form, passwordChanged = false,
        passwordError = passwordError.takeIf { form.currentPassword == passwordForm.currentPassword },
        newPasswordError = newPasswordError.takeIf { form.newPassword == passwordForm.newPassword })

internal fun AccountUiState.changingPassword(): AccountUiState =
    copy(isChangingPassword = true, passwordError = null, newPasswordError = null, passwordChanged = false)

internal fun AccountUiState.passwordChanged(): AccountUiState =
    copy(isChangingPassword = false, passwordChanged = true, passwordForm = PasswordForm())
