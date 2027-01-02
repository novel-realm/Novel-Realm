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
 * core/common/src/main/kotlin/eu/kanade/tachiyomi/network/NetworkHelper.kt
 * Modified for Novel Realm.
 */
package com.novelrealm.mobile.core.sitenetwork.sites

import android.content.Context
import com.novelrealm.mobile.core.network.UncaughtExceptionInterceptor
import com.novelrealm.mobile.core.sitenetwork.checks.SiteChecks
import com.novelrealm.mobile.core.sitenetwork.cloudflare.CloudflareCheck
import com.novelrealm.mobile.core.sitenetwork.cloudflare.CloudflareInterceptor
import com.novelrealm.mobile.core.sitenetwork.cloudflare.HiddenWebView
import com.novelrealm.mobile.core.sitenetwork.dns.DohProvider
import com.novelrealm.mobile.core.sitenetwork.dns.dnsOverHttps
import com.novelrealm.mobile.core.sitenetwork.ratelimit.HostRateLimits
import com.novelrealm.mobile.core.sitenetwork.ratelimit.RateLimitInterceptor
import com.novelrealm.mobile.core.sitenetwork.webview.AndroidCookieJar
import java.io.File
import java.util.concurrent.TimeUnit
import okhttp3.Cache
import okhttp3.OkHttpClient
import okhttp3.brotli.BrotliInterceptor
import okhttp3.logging.HttpLoggingInterceptor

/** As Mihon's network cache and timeouts. */
private const val CACHE_BYTES = 5L * 1024 * 1024
private const val CONNECT_TIMEOUT_SECONDS = 30L
private const val READ_TIMEOUT_SECONDS = 30L
private const val CALL_TIMEOUT_MINUTES = 2L

/** [log] receives the headers of every request to a site and the solving of each challenge; none, nothing is logged. */
data class SiteNetworkConfig(
    val context: Context,
    val cacheDirectory: File,
    val doh: DohProvider?,
    val userAgent: SiteUserAgent,
    val log: ((String) -> Unit)? = null,
)

/**
 * Mihon's `NetworkHelper`, for the novel sites alone: the clients the sources read the sites with, their cookies,
 * shared with every WebView, and the budget of each host. Nothing of the Novel Realm API rides on them, neither the
 * member's token nor the API's cookies, its language or its offline cache: the sites never see who the member is. The
 * DNS the member chose applies from the next start of the app, as in Mihon.
 */
class SiteNetwork(private val config: SiteNetworkConfig) {

    val cookieJar = AndroidCookieJar()

    val rateLimits = HostRateLimits()

    val userAgent: SiteUserAgent get() = config.userAgent

    internal val hiddenCheck by lazy {
        val browser = HiddenWebView(config.context, cookieJar, config.userAgent::current)

        CloudflareCheck(cookieJar, browser, config.log ?: {})
    }

    /** The index, repositories, files and images with no known source never ask for a page on screen. */
    val client: OkHttpClient by lazy { sourceClient() }

    /** The sources in the app read over HTTPS. Their calls can wait for the member in the calling coroutine. */
    internal fun sourceClient(checks: SiteChecks? = null): OkHttpClient =
        siteBuilder(checks).addNetworkInterceptor(HttpsOnlyInterceptor()).build()

    /** An extension can read plain HTTP too. Its engine hands pages to the checks and its covers use raw calls. */
    val extensionClient: OkHttpClient by lazy { siteBuilder(null).build() }

    private fun siteBuilder(checks: SiteChecks?) = browser.newBuilder()
        .addInterceptor(CloudflareInterceptor(hiddenCheck, checks))
        .addInterceptor(RateLimitInterceptor(rateLimits))

    // What both clients share, their connections and their cache included.
    private val browser: OkHttpClient by lazy {
        val builder = OkHttpClient.Builder()
            .cookieJar(cookieJar)
            .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .callTimeout(CALL_TIMEOUT_MINUTES, TimeUnit.MINUTES)
            .cache(Cache(config.cacheDirectory, CACHE_BYTES))
            .addInterceptor(UncaughtExceptionInterceptor())
            .addInterceptor(UserAgentInterceptor(config.userAgent::current))
            .addInterceptor(BrotliInterceptor)

        config.log?.let { builder.addNetworkInterceptor(headersLogging(it)) }
        config.doh?.let(builder::dnsOverHttps)

        builder.build()
    }
}

/** Mihon's verbose logging, the headers of each request and answer, without the cookies the sites gave the member. */
internal fun headersLogging(log: (String) -> Unit) = HttpLoggingInterceptor(log).apply {
    level = HttpLoggingInterceptor.Level.HEADERS
    redactHeader("Authorization")
    redactHeader("Cookie")
    redactHeader("Set-Cookie")
}
