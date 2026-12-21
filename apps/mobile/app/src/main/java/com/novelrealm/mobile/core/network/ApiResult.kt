package com.novelrealm.mobile.core.network

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.novelrealm.client.model.FieldViolation
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.io.IOException
import java.net.HttpURLConnection.HTTP_CLIENT_TIMEOUT
import java.net.HttpURLConnection.HTTP_INTERNAL_ERROR
import java.net.HttpURLConnection.HTTP_UNAUTHORIZED

private const val UNREACHABLE_NETWORK = "Network unreachable"
private const val UNKNOWN_ERROR = "Unknown error"
private const val HTTP_TOO_MANY_REQUESTS = 429

/** How a call failed: the server answered with an error status, no answer arrived, or the answer did not decode. */
enum class ApiErrorKind { Http, Connection, Decode }

/** `code` is the HTTP status of an error answer, and null when the call failed without one. */
sealed interface ApiResult<out T> {

    data class Success<T>(val data: T) : ApiResult<T>

    data class Error(
        val code: Int?,
        val message: String,
        val kind: ApiErrorKind = if (code == null) ApiErrorKind.Connection else ApiErrorKind.Http,
        val reason: String? = null,
        val args: Map<String, String> = emptyMap(),
        val violations: List<FieldViolation> = emptyList(),
    ) : ApiResult<Nothing>
}

/** The server was not reached, so data kept on the device may stand in for its answer. */
val ApiResult.Error.isConnectionFailure: Boolean get() = kind == ApiErrorKind.Connection

internal fun ApiResult.Error.hasReason(expected: String, legacyStatus: Int): Boolean =
    reason?.let { it == expected } ?: (code == legacyStatus)

/** What became of a write the app keeps on the device until the server has it. */
enum class WriteFate { Delivered, Later, Refused }

/**
 * The one retry policy of the writes the app must deliver: a lost connection, a server failing for now (5xx), a
 * timeout (408) or a limit (429) send the write again later, and so does a 401, which waits for the session to come
 * back; any other 4xx refuses it for good. An answer that did not decode came with a 2xx: the server has the write.
 */
val ApiResult<*>.writeFate: WriteFate get() = when (this) {
    is ApiResult.Success -> WriteFate.Delivered
    is ApiResult.Error -> when {
        kind == ApiErrorKind.Decode -> WriteFate.Delivered
        code == null || code >= HTTP_INTERNAL_ERROR -> WriteFate.Later
        code == HTTP_UNAUTHORIZED || code == HTTP_CLIENT_TIMEOUT || code == HTTP_TOO_MANY_REQUESTS -> WriteFate.Later
        else -> WriteFate.Refused
    }
}

/** The write failed for now and goes again later, by [writeFate]. */
val ApiResult.Error.isTransient: Boolean get() = writeFate == WriteFate.Later

fun <T> ApiResult<T>.dataOrNull(): T? = (this as? ApiResult.Success)?.data

@Serializable
private data class ApiErrorBody(
    val message: String? = null,
    val code: String? = null,
    val args: Map<String, String> = emptyMap(),
    val violations: List<FieldViolation> = emptyList(),
)

private val errorJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
}

/** The `code` of an error body of the API, or null when [text] is not one. */
internal fun errorCodeOf(text: String): String? =
    runCatching { errorJson.decodeFromString<ApiErrorBody>(text).code }.getOrNull()

/**
 * Runs a Retrofit call and turns the ways it fails into an [ApiResult.Error]: the server answered with an error status
 * ([HttpException]), the network failed ([IOException]), the body did not match its DTO (a `SerializationException`,
 * which is an [IllegalArgumentException]), or the server sent no body for a non-null type
 * ([KotlinNullPointerException]).
 */
suspend fun <T> safeApiCall(block: suspend () -> T): ApiResult<T> {
    val session = CommunityTerms.active
    val result = apiAttempt(block)

    // Only the explicit precondition failure can resume the same write, exactly once.
    return if (result is ApiResult.Error && result.reason == "COMMUNITY_TERMS_REQUIRED" &&
        session?.ask() == true) apiAttempt(block) else result
}

private suspend fun <T> apiAttempt(block: suspend () -> T): ApiResult<T> =
    try {
        ApiResult.Success(block())
    } catch (error: HttpException) {
        error.asApiError()
    } catch (error: IOException) {
        ApiResult.Error(null, error.message ?: UNREACHABLE_NETWORK)
    } catch (error: IllegalArgumentException) {
        ApiResult.Error(null, error.message ?: UNKNOWN_ERROR, ApiErrorKind.Decode)
    } catch (error: KotlinNullPointerException) {
        ApiResult.Error(null, error.message ?: UNKNOWN_ERROR, ApiErrorKind.Decode)
    }

/** How an HTTP error is worded: the server's own message, a generic one, or a generic one for a 5xx only. */
internal enum class HttpMessagePolicy { ServerMessage, Sanitized, ServerUnavailable }

private fun HttpException.asApiError(): ApiResult.Error {
    val body = runCatching {
        response()?.errorBody()?.string()?.let { errorJson.decodeFromString<ApiErrorBody>(it) }
    }.getOrNull()

    val wait = response()?.headers()?.get("Retry-After")?.toLongOrNull()?.takeIf { it > 0 }
    val arguments = if (wait != null && code() == HTTP_TOO_MANY_REQUESTS) {
        body?.args.orEmpty() + ("retryAfterSeconds" to wait.toString())
    } else body?.args.orEmpty()

    return ApiResult.Error(code(), body?.message?.takeIf(String::isNotBlank) ?: message(),
        reason = body?.code, args = arguments, violations = body?.violations.orEmpty())
}

/** Concurrent contributions wait on one sheet. A session change invalidates every pending retry. */
internal class CommunityTerms(private val current: () -> Boolean) {
    @Volatile private var closed = false
    private val request = MutableStateFlow<CompletableDeferred<Boolean>?>(null)
    val pending = request.asStateFlow()

    suspend fun ask(): Boolean {
        val answer = synchronized(this) {
            if (closed || !current()) return false

            request.value ?: CompletableDeferred<Boolean>().also { request.value = it }
        }

        return answer.await() && !closed && current()
    }

    @Synchronized
    fun finish(answer: CompletableDeferred<Boolean>, accepted: Boolean) {
        if (request.value !== answer) return

        request.value = null
        answer.complete(accepted && current())
    }

    @Synchronized
    fun close() {
        closed = true

        if (active === this) active = null
        request.value?.let { finish(it, false) }
    }

    companion object {
        @Volatile var active: CommunityTerms? = null
    }
}
