package com.novelrealm.mobile.core.ui.error

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.network.ApiErrorKind
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.loadorder.freshClasses
import org.junit.Assert.assertEquals
import org.junit.Test

private const val NOT_FOUND = 404
private const val UNAUTHORIZED = 401
private const val BAD_REQUEST = 400
private const val GONE = 410
private const val TOO_MANY = 429
private const val BAD_GATEWAY = 502
private const val SERVER_MESSAGE = "Email ou mot de passe incorrect"

private val offline = UiText.Resource(R.string.error_network_unreachable_message)
private val expired = UiText.Resource(R.string.error_session_expired_message)
private val undecoded = UiText.Resource(R.string.error_unexpected_answer_message)

class ApiErrorTextTest {

    @Test
    fun delayedCardFailuresUseTheCurrentLanguageEvenWithoutServerText() {
        val print = ApiResult.Error(NOT_FOUND, "", reason = "QUOTE_PRINT_NOT_FOUND")
        val style = ApiResult.Error(BAD_REQUEST, "", reason = "CARD_STYLE_LIMIT")

        assertEquals(UiText.Resource(R.string.error_api_quote_print_not_found), print.toUiText())
        assertEquals(UiText.Resource(R.string.error_api_card_style_limit), style.toUiText())
    }

    @Test
    fun undecodableAnswerAsksForAnUpdateRatherThanTheConnection() {
        val failure = ApiResult.Error(null, "Unexpected JSON token", ApiErrorKind.Decode)

        assertEquals(undecoded, failure.toUiText())
    }

    @Test
    fun aFailureWithoutStatusBlamesTheConnectionOnlyWhenNoAnswerArrived() {
        val unreached = ApiResult.Error(null, "timeout")

        assertEquals(offline, unreached.toUiText())
    }

    @Test
    fun anHttpErrorWithoutACodeIsWordedByItsStatus() {
        val unavailable = UiText.Resource(R.string.error_api_service_unavailable)
        val gone = UiText.Resource(R.string.error_api_resource_gone)
        val failures = listOf(null, UNAUTHORIZED, NOT_FOUND, GONE, TOO_MANY, BAD_GATEWAY, BAD_REQUEST)
            .map { ApiResult.Error(it, SERVER_MESSAGE).toUiText() }

        assertEquals(listOf(offline, expired, gone, gone, UiText.Resource(R.string.error_api_too_many_requests),
            unavailable, UiText.Raw(SERVER_MESSAGE)), failures)
        assertEquals(UiText.Resource(R.string.error_status_message, listOf(BAD_REQUEST)),
            ApiResult.Error(BAD_REQUEST, " ").toUiText())
    }

    @Test
    fun aWaitIsSaidInTheLargestUnitItFillsAndNeverShortened() {
        val waits = listOf(1, 59, 60, 61, 3_599, 3_601, 43_184).map { seconds ->
            ApiResult.Error(TOO_MANY, "", reason = "TOO_MANY_REQUESTS", args = mapOf("retryAfterSeconds" to "$seconds"))
                .toUiText() as UiText.Plural
        }

        assertEquals(listOf(R.plurals.community_retry_delay to 1, R.plurals.community_retry_delay to 59,
            R.plurals.community_retry_delay_minutes to 1, R.plurals.community_retry_delay_minutes to 2,
            R.plurals.community_retry_delay_minutes to 60, R.plurals.community_retry_delay_hours to 2,
            R.plurals.community_retry_delay_hours to 12), waits.map { it.id to it.count })
    }

    @Test
    fun knownReasonsTakePrecedenceAndUseTypedQuantities() {
        val args = mapOf("max" to "30", "min" to "3")
        val bounded = ApiResult.Error(400, SERVER_MESSAGE, reason = "PSEUDO_LENGTH", args = args)
        val named = ApiResult.Error(400, SERVER_MESSAGE, reason = "INVALID_PARAMETER", args = mapOf("name" to "%1\$s"))

        assertEquals(UiText.Plural(R.plurals.error_api_pseudo_length, 30, listOf(3, 30)), bounded.toUiText())
        assertEquals(UiText.Resource(R.string.error_api_invalid_parameter, listOf("%1\$s")),
            named.toUiText())
        assertEquals(UiText.Resource(R.string.error_api_invalid_credentials),
            ApiResult.Error(UNAUTHORIZED, SERVER_MESSAGE, reason = "INVALID_CREDENTIALS").toUiText())
    }

    @Test
    fun unknownCodesAndUnusableArgumentsKeepTheRequestedFallback() {
        val failure = ApiResult.Error(400, SERVER_MESSAGE, reason = "FUTURE_CODE")

        assertEquals(UiText.Raw(SERVER_MESSAGE), failure.toUiText())
        assertEquals(UiText.Raw(SERVER_MESSAGE), failure.copy(code = BAD_GATEWAY).toUiText())
        assertEquals(UiText.Raw(SERVER_MESSAGE),
            failure.copy(reason = "PASSWORD_TOO_SHORT", args = mapOf("min" to "eight")).toUiText())
        assertEquals(UiText.Raw(SERVER_MESSAGE), failure.copy(reason = "INVALID_PARAMETER").toUiText())
    }

    @Test
    fun eachPartOfTheErrorsCanBeReadBeforeTheWholeList() {
        val parts = mapOf("Account" to "getAccountErrors", "Community" to "getSocialErrors",
            "Messaging" to "getMessagingErrors", "Platform" to "getPlatformErrors", "Reading" to "getCatalogErrors")

        val read = parts.mapValues { (part, getter) ->
            val file = Class.forName("com.novelrealm.mobile.core.ui.error.${part}ErrorTextKt", true, freshClasses())
            (file.getMethod(getter).invoke(null) as Map<*, *>).keys
        }

        val expected = mapOf("Account" to accountErrors.keys, "Community" to socialErrors.keys,
            "Messaging" to messagingErrors.keys, "Platform" to platformErrors.keys, "Reading" to catalogErrors.keys)

        assertEquals(expected, read)
    }
}
