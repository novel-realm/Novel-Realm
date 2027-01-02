/*
 * Copyright 2015 Javier Tomás
 * Copyright 2024 Mihon Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * Ported from Mihon (https://github.com/mihonapp/mihon) at commit 6770b88:
 * core/common/src/main/kotlin/eu/kanade/tachiyomi/network/interceptor/CloudflareInterceptor.kt
 * Modified for Novel Realm.
 */
package com.novelrealm.mobile.core.sitenetwork.cloudflare

import com.novelrealm.mobile.core.sitenetwork.checks.CheckStep
import com.novelrealm.mobile.core.sitenetwork.checks.SiteCheck
import com.novelrealm.mobile.core.sitenetwork.checks.SiteChecks
import com.novelrealm.mobile.core.sitenetwork.sites.CloudflareSolveException
import com.novelrealm.mobile.core.sitenetwork.sites.CloudflareSolveException.Reason
import com.novelrealm.mobile.core.sitenetwork.webview.AndroidCookieJar
import com.novelrealm.mobile.core.sitenetwork.webview.toWebViewHeaders
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.read
import kotlin.concurrent.write
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response

internal const val MITIGATED_HEADER = "cf-mitigated"
internal const val CHALLENGE = "challenge"
internal val CLEARANCE_COOKIES = listOf("cf_clearance")
private val CLOUDFLARE_SERVERS = setOf("cloudflare-nginx", "cloudflare")
private const val ACCEPT_ENCODING = "Accept-Encoding"

/** What gets a clearance for a request that met a challenge: the hidden WebView in the app, a fake in the tests. */
internal interface ChallengeSolver {

    /** Whether a challenge can be solved on this device, getting ready for it if so. */
    fun prepare(): Boolean

    /** Returns once a clearance other than [clearance] is in the cookies, or throws a `SiteException` telling why. */
    fun solve(request: Request, clearance: String?)
}

/**
 * Raw calls, including images, can only try the hidden browser. A source that awaits the answer through [checks]
 * handles both steps outside OkHttp, where a page shown to the reader holds no connection or call timeout.
 */
class CloudflareInterceptor internal constructor(
    private val hidden: CloudflareCheck,
    internal val checks: SiteChecks? = null,
) : Interceptor {

    internal constructor(cookies: AndroidCookieJar, solver: ChallengeSolver, log: (String) -> Unit = {}) :
        this(CloudflareCheck(cookies, solver, log))

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()

        if (request.tag(SiteChecks::class.java) != null || request.body?.isOneShot() == true) {
            return chain.proceed(request)
        }

        return hidden.retry(request) { chain.proceed(request) }
    }
}

/** The same hidden WebView and per-host lock for a source, an extension and their covers. */
internal class CloudflareCheck(
    private val cookies: AndroidCookieJar,
    private val solver: ChallengeSolver,
    private val log: (String) -> Unit,
    private val solving: CoroutineDispatcher = Dispatchers.IO,
) : CheckStep {
    private val hostLocks = ConcurrentHashMap<String, ReentrantReadWriteLock>()

    private fun lock(url: HttpUrl) = hostLocks.computeIfAbsent(url.host) { ReentrantReadWriteLock() }

    /** A raw request waits for a check in progress. Only a challenge needs a second look at the cookies. */
    fun retry(request: Request, send: () -> Response): Response {
        val before = lock(request.url).read {
            val response = send()

            if (!isChallenge(response)) return response

            response.close()

            cookies.clearance(request.url)
        }

        tryOnce(request, before)

        return send()
    }

    private fun tryOnce(request: Request, before: String?) = lock(request.url).write {
        if (!cookies.isCleared(request.url, before)) solve(request, before)
    }

    override suspend fun pass(check: SiteCheck): Boolean = withContext(solving) {
        val page = Request.Builder().url(check.url).apply {
            check.userAgent?.let { header("User-Agent", it) }
            check.referer?.let { header("Referer", it) }
        }.build()

        try {
            tryOnce(page, cookies.clearance(page.url))
            true
        } catch (_: IOException) {
            false
        }
    }

    private fun solve(request: Request, clearance: String?) {
        if (!solver.prepare()) {
            throw CloudflareSolveException(request.url.toString(), Reason.WEBVIEW_MISSING)
        }

        cookies.remove(request.url, CLEARANCE_COOKIES, 0)
        log("Cloudflare challenge on ${request.url.host}: solving it in the hidden WebView")

        // OkHttp hands only an IOException to the callback of an asynchronous call: anything else would kill the app.
        runCatching { solver.solve(request, clearance) }.onSuccess {
            log("Cloudflare challenge on ${request.url.host}: solved")
        }.getOrElse { failure ->
            log("Cloudflare challenge on ${request.url.host}: not solved, $failure")

            throw when (failure) {
                is IOException, !is Exception -> failure
                else -> CloudflareSolveException(request.url.toString(), Reason.FAILED, failure)
            }
        }
    }
}

/**
 * The official way to detect a challenge: https://developers.cloudflare.com/cloudflare-challenges/challenge-types/
 * challenge-pages/detect-response/
 */
internal fun isChallenge(response: Response): Boolean =
    response.header(MITIGATED_HEADER) == CHALLENGE && response.header("Server") in CLOUDFLARE_SERVERS

/**
 * The headers the hidden WebView loads a challenge with: those of the request, as Mihon's, but for the encodings.
 * Our Brotli interceptor runs ahead of this one and writes `Accept-Encoding: br,gzip` into the request this one sees;
 * Mihon's client adds no Brotli interceptor at the commit ported, so its request reaches this point without the
 * header, OkHttp adding gzip only once on the network. Chromium announces its own encodings; a page asked with
 * OkHttp's list instead is one Cloudflare sees through, and answers with an interactive challenge.
 */
internal fun challengeHeaders(request: Request): Map<String, String> =
    request.headers.toWebViewHeaders().filterKeys { !it.equals(ACCEPT_ENCODING, ignoreCase = true) }

internal fun AndroidCookieJar.clearance(url: HttpUrl): String? =
    get(url).firstOrNull { it.name in CLEARANCE_COOKIES }?.value

/** Whether a clearance other than [previous] has landed in the cookies of [url]. */
internal fun AndroidCookieJar.isCleared(url: HttpUrl, previous: String?): Boolean {
    val clearance = clearance(url)

    return !clearance.isNullOrBlank() && clearance != previous
}
