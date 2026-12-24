package com.novelrealm.mobile.core.ui.error

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.network.ApiErrorKind
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.HTTP_TOO_MANY_REQUESTS
import com.novelrealm.mobile.core.network.isGone
import java.net.HttpURLConnection.HTTP_INTERNAL_ERROR
import java.net.HttpURLConnection.HTTP_UNAUTHORIZED

internal typealias ErrorWording = (Map<String, String>) -> UiText?

internal fun stringText(@StringRes id: Int, vararg names: String): ErrorWording = wording@{ args ->
    UiText.Resource(id, names.map { args[it] ?: return@wording null })
}

// In a range such as “between 1 and 2 characters”, the noun agrees with the last bound.
internal fun pluralText(@PluralsRes id: Int, vararg names: String): ErrorWording = wording@{ args ->
    val counts = names.map { args[it]?.toIntOrNull() ?: return@wording null }

    UiText.Plural(id, counts.last(), counts)
}

// Lazy: each of these maps words its errors with the functions above, so it needs this file loaded before it is built.
internal val apiErrors by lazy {
    platformErrors + accountErrors + catalogErrors + reviewErrors + discussionErrors + passageErrors +
        notificationErrors + socialErrors + messagingErrors + syncErrors
}

internal fun ApiResult.Error.catalogueText(): UiText? =
    retryDelay()?.takeIf { reason == "TOO_MANY_REQUESTS" } ?: apiErrors[reason]?.invoke(args)

/** How long the server asks to wait, in the largest unit the delay fills and never less than it, so that it holds. */
private fun ApiResult.Error.retryDelay(): UiText? {
    val seconds = args["retryAfterSeconds"]?.toIntOrNull() ?: return null
    val (text, count) = when {
        seconds < MINUTE -> R.plurals.community_retry_delay to seconds
        seconds < HOUR -> R.plurals.community_retry_delay_minutes to seconds.inUnits(MINUTE)
        else -> R.plurals.community_retry_delay_hours to seconds.inUnits(HOUR)
    }

    return UiText.Plural(text, count, listOf(count))
}

private fun Int.inUnits(unit: Int): Int = (this + unit - 1) / unit

internal fun ApiResult.Error.fieldText(field: String): UiText? =
    violations.firstOrNull { it.field == field }?.let {
        apiErrors[it.code]?.invoke(it.args) ?: UiText.Raw(it.message)
    }

/**
 * The one wording of a failure: the text of its code, else the server's own words for a code this version does not
 * know, else what its status says. A failure without a code comes from what stands before the server.
 */
internal fun ApiResult.Error.toUiText(): UiText = catalogueText() ?: when {
    kind == ApiErrorKind.Decode -> UiText.Resource(R.string.error_unexpected_answer_message)
    code == null -> UiText.Resource(R.string.error_network_unreachable_message)
    code == HTTP_UNAUTHORIZED -> UiText.Resource(R.string.error_session_expired_message)
    code == HTTP_TOO_MANY_REQUESTS -> retryDelay() ?: UiText.Resource(R.string.error_api_too_many_requests)
    reason != null && message.isNotBlank() -> UiText.Raw(message)
    code >= HTTP_INTERNAL_ERROR -> UiText.Resource(R.string.error_api_service_unavailable)
    isGone -> UiText.Resource(R.string.error_api_resource_gone)
    message.isBlank() -> UiText.Resource(R.string.error_status_message, listOf(code))
    else -> UiText.Raw(message)
}

private const val MINUTE = 60

private const val HOUR = 60 * MINUTE
