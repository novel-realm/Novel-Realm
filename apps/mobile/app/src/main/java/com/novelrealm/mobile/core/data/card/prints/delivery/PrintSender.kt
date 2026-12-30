package com.novelrealm.mobile.core.data.card.prints.delivery

import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.network.ApiErrorKind
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.dataOrNull
import com.novelrealm.mobile.core.network.isTransient
import java.net.HttpURLConnection.HTTP_NOT_FOUND

fun interface PrintSender {
    /** A print with an id is uploaded again only after the server confirms it expired. */
    suspend fun upload(quoteId: Long, print: CardPrint): ApiResult<Long?>

    companion object {
        internal val unavailable = PrintSender { _, _ -> ApiResult.Error(null, "Cannot send print") }
    }
}

// Before migration 56 the server has neither card endpoint. Deleted quotes and styles have their own error codes.
private val ApiResult.Error.endpointMissing: Boolean get() = code == HTTP_NOT_FOUND && reason == "RESOURCE_NOT_FOUND"

internal val ApiResult.Error.retryPrint: Boolean get() = isTransient || kind == ApiErrorKind.Decode || endpointMissing

private fun CardPrint.expired(answer: ApiResult<*>): Boolean =
    local != null && recipe != null && (answer as? ApiResult.Error)?.reason == "QUOTE_PRINT_NOT_FOUND"

internal suspend fun <T> PrintSender.withPrint(
    quoteId: Long,
    print: CardPrint,
    send: suspend (CardPrint) -> ApiResult<T>,
): ApiResult<T> {
    if (print.id != null) {
        val answer = send(print)

        if (!print.expired(answer)) return answer
    }

    val result = upload(quoteId, print)

    val id = result.dataOrNull()

    // A successful write without a readable id can be repeated. The message itself has not left yet.
    return when {
        id != null -> send(print.copy(id = id))
        result is ApiResult.Error && result.kind != ApiErrorKind.Decode && !result.endpointMissing -> result
        else -> ApiResult.Error(null, "Missing print id")
    }
}
