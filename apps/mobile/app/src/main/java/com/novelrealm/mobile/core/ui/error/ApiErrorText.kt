package com.novelrealm.mobile.core.ui.error

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.network.ApiErrorKind
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.HttpMessagePolicy
import java.net.HttpURLConnection.HTTP_INTERNAL_ERROR
import java.net.HttpURLConnection.HTTP_UNAUTHORIZED
import java.net.HttpURLConnection.HTTP_VERSION

internal typealias ErrorWording = (Map<String, String>) -> UiText?

internal fun stringText(@StringRes id: Int, vararg names: String): ErrorWording = wording@{ args ->
    UiText.Resource(id, names.map { args[it] ?: return@wording null })
}

// In a range such as “between 1 and 2 characters”, the noun agrees with the last bound.
internal fun pluralText(@PluralsRes id: Int, vararg names: String): ErrorWording = wording@{ args ->
    val counts = names.map { args[it]?.toIntOrNull() ?: return@wording null }

    UiText.Plural(id, counts.last(), counts)
}

internal val apiErrors = platformErrors + accountErrors + catalogErrors + reviewErrors + discussionErrors +
    passageErrors + notificationErrors + socialErrors + messagingErrors + syncErrors

internal fun ApiResult.Error.catalogueText(): UiText? {
    val seconds = args["retryAfterSeconds"]?.toIntOrNull()

    return if (reason == "TOO_MANY_REQUESTS" && seconds != null) {
        UiText.Plural(R.plurals.community_retry_delay, seconds, listOf(seconds))
    } else apiErrors[reason]?.invoke(args)
}

internal fun ApiResult.Error.fieldText(field: String): UiText? =
    violations.firstOrNull { it.field == field }?.let {
        apiErrors[it.code]?.invoke(it.args) ?: UiText.Raw(it.message)
    }

internal fun ApiResult.Error.toUiText(policy: HttpMessagePolicy = HttpMessagePolicy.ServerMessage): UiText =
    catalogueText() ?: fallbackText(policy)

private fun ApiResult.Error.fallbackText(policy: HttpMessagePolicy): UiText = when {
    kind == ApiErrorKind.Decode -> UiText.Resource(R.string.error_unexpected_answer_message)
    code == null -> UiText.Resource(R.string.error_network_unreachable_message)
    code == HTTP_UNAUTHORIZED -> UiText.Resource(R.string.error_session_expired_message)
    policy == HttpMessagePolicy.Sanitized -> UiText.Resource(R.string.error_request_failed_message)
    policy == HttpMessagePolicy.ServerUnavailable && code in HTTP_INTERNAL_ERROR..HTTP_VERSION ->
        UiText.Resource(R.string.error_server_unavailable_message)
    message.isBlank() -> UiText.Resource(R.string.error_status_message, listOf(code))
    else -> UiText.Raw(message)
}

/** The words of a failure without an HTTP status: [unreached] when no answer arrived, and the decode case otherwise. */
internal fun ApiResult.Error.withoutStatusText(unreached: UiText): UiText =
    if (kind == ApiErrorKind.Decode) UiText.Resource(R.string.error_unexpected_answer_message) else unreached
