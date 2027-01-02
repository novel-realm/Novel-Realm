// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, core/common/src/main/kotlin/eu/kanade/tachiyomi/network/OkHttpExtensions.kt
// (await, awaitSuccess), and from keiyoushi/extensions-source at f8ef75b4, core/src/main/kotlin/keiyoushi/network/
// OkHttp.kt (call, get, post) and core/src/main/kotlin/keiyoushi/utils/Json.kt (parseAs).
// Modified for Novel Realm: without RxJava, without the Fetch tags of keiyoushi's browser headers, with the Json
// passed by the caller rather than injected, and parseAs decoding from the stream of the body without okio's Json and
// failing as a changed page on anything else than its JSON; a challenge of Cloudflare the interceptor could not pass
// fails as one, so that the screens offer it in the WebView, and any other answer fails with its code.
package com.novelrealm.mobile.core.data.source.http

import com.novelrealm.mobile.core.data.source.catalogue.PageChangedException
import com.novelrealm.mobile.core.sitenetwork.cloudflare.CloudflareInterceptor
import com.novelrealm.mobile.core.sitenetwork.cloudflare.isChallenge
import com.novelrealm.mobile.core.sitenetwork.sites.CloudflareChallengeException
import com.novelrealm.mobile.core.sitenetwork.sites.SiteException
import java.io.IOException
import kotlin.coroutines.resumeWithException
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.serializer
import okhttp3.CacheControl
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response

/** A page of a site stays fresh ten minutes in the cache of a client that has one. */
val DEFAULT_CACHE_CONTROL: CacheControl = CacheControl.Builder().maxAge(10.minutes).build()

// OkHttp fails on its own thread. Capture the stack of the caller before handing the request to it.
private suspend fun Call.await(callStack: Array<StackTraceElement>): Response {
    currentCoroutineContext()[SiteFetches]?.record(request().url)

    return suspendCancellableCoroutine { continuation ->
        continuation.invokeOnCancellation { cancel() }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (!continuation.isCancelled) continuation.resumeWithException(e.withCallerStack(callStack))
            }

            override fun onResponse(call: Call, response: Response) {
                continuation.resume(response) { _, value, _ -> value.close() }
            }
        })
    }
}

// The stack of the caller, kept so that a failure of the call says which request of the source sent it.
private const val CALLER = "The request was sent from here"

// A failure a screen acts on, such as a Cloudflare challenge, keeps its type and carries the stack of the caller
// beside its own; any other is wrapped, as in Mihon.
private fun IOException.withCallerStack(callStack: Array<StackTraceElement>): IOException =
    if (this is SiteException) {
        apply { addSuppressed(Exception(CALLER).apply { stackTrace = callStack }) }
    } else {
        IOException(message, this).apply { stackTrace = callStack }
    }

/** Sends this call without blocking a thread, whatever the code of the answer. */
suspend fun Call.await(): Response = await(Exception(CALLER).stackTrace)

/**
 * As [await], failing with [HttpException] when the code of the answer is not 2xx, or with a challenge when Cloudflare
 * still asks for one once the interceptor did what it could.
 */
suspend fun Call.awaitSuccess(): Response {
    val callStack = Exception(CALLER).stackTrace

    return await(callStack).requireSuccess(callStack)
}

private fun Response.requireSuccess(callStack: Array<StackTraceElement>): Response {
    if (isSuccessful) return this

    close()

    throw failure().apply { stackTrace = callStack }
}

/** Why this answer, whose code is outside 2xx, gives no page: a challenge of Cloudflare, or its code. */
internal fun Response.failure(): SiteException {
    val url = request.url.toString()

    return if (isChallenge(this)) CloudflareChallengeException(url) else HttpException(code, url)
}

/** Sends [request] as built, failing with [HttpException] on a code outside 2xx when [ensureSuccess]. */
suspend fun OkHttpClient.call(request: Request, ensureSuccess: Boolean = true): Response {
    val checks = interceptors.firstNotNullOfOrNull { (it as? CloudflareInterceptor)?.checks }
    val callStack = Exception(CALLER).stackTrace
    val response = if (checks == null) newCall(request).await(callStack) else checkedResponse(request, checks).second

    return if (ensureSuccess) response.requireSuccess(callStack) else response
}

suspend fun OkHttpClient.get(
    url: HttpUrl,
    headers: Headers,
    cacheControl: CacheControl = DEFAULT_CACHE_CONTROL,
    ensureSuccess: Boolean = true,
): Response = call(getRequest(url, headers, cacheControl), ensureSuccess)

suspend fun OkHttpClient.get(
    url: String,
    headers: Headers,
    cacheControl: CacheControl = DEFAULT_CACHE_CONTROL,
    ensureSuccess: Boolean = true,
): Response = get(url.toHttpUrl(), headers, cacheControl, ensureSuccess)

suspend fun OkHttpClient.post(
    url: HttpUrl,
    headers: Headers,
    body: RequestBody,
    ensureSuccess: Boolean = true,
): Response = call(postRequest(url, headers, body), ensureSuccess)

/**
 * Decodes the body of this answer as [T] with [json] as it streams in, never whole in memory, then closes it. A page in
 * place of the JSON, as the portal of a Wi-Fi answers, fails with [PageChangedException].
 */
@OptIn(ExperimentalSerializationApi::class)
inline fun <reified T> Response.parseAs(json: Json): T = use {
    try {
        json.decodeFromStream(serializer<T>(), it.body.byteStream())
    } catch (failure: SerializationException) {
        throw PageChangedException(it.request.url.toString(), "JSON", failure)
    }
}
