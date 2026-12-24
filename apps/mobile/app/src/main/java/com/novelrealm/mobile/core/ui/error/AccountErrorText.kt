package com.novelrealm.mobile.core.ui.error

import com.novelrealm.mobile.R

internal val accountErrors = mapOf(
    "INVALID_CREDENTIALS" to stringText(R.string.error_api_invalid_credentials),
    "EMAIL_TAKEN" to stringText(R.string.error_api_email_taken),
    "PSEUDO_TAKEN" to stringText(R.string.error_api_pseudo_taken),
    "PSEUDO_REQUIRED" to stringText(R.string.error_api_pseudo_required),
    "PSEUDO_LENGTH" to pluralText(R.plurals.error_api_pseudo_length, "min", "max"),
    "PSEUDO_IS_PASSWORD" to stringText(R.string.error_api_pseudo_is_password),
    "EMAIL_REQUIRED" to stringText(R.string.error_api_email_required),
    "EMAIL_INVALID" to stringText(R.string.error_api_email_invalid),
    "EMAIL_LENGTH" to pluralText(R.plurals.error_api_email_length, "min", "max"),
    "PASSWORD_REQUIRED" to stringText(R.string.error_api_password_required),
    "PASSWORD_TOO_SHORT" to pluralText(R.plurals.error_api_password_too_short, "min"),
    "PASSWORD_TOO_LONG" to pluralText(R.plurals.error_api_password_too_long, "value"),
    "CURRENT_PASSWORD_REQUIRED" to stringText(R.string.error_api_current_password_required),
    "NEW_PASSWORD_REQUIRED" to stringText(R.string.error_api_new_password_required),
    "BIO_TOO_LONG" to pluralText(R.plurals.error_api_bio_too_long, "max"),
    "WRONG_CURRENT_PASSWORD" to stringText(R.string.error_api_wrong_current_password),
    "PASSWORD_MANAGED_BY_GOOGLE" to stringText(R.string.error_api_password_managed_by_google),
    "USER_NOT_FOUND" to stringText(R.string.error_api_user_not_found),
    "TOO_MANY_ATTEMPTS" to pluralText(R.plurals.error_api_too_many_attempts, "minutes"),
    "LANGUAGE_INVALID" to stringText(R.string.error_api_language_invalid),
)
