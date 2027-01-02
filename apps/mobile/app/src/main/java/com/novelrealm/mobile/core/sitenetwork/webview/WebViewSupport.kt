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
 * core/common/src/main/kotlin/eu/kanade/tachiyomi/util/system/WebViewUtil.kt
 * Modified for Novel Realm.
 */
package com.novelrealm.mobile.core.sitenetwork.webview

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/** What the app needs to know of the system's WebView before it opens one, as Mihon's `WebViewUtil`. */
object WebViewSupport {

    /** Below this major version a failed Cloudflare solve asks for an update of the WebView app. */
    const val MINIMUM_VERSION = 118

    /** The major version of the system's WebView, or null when none is installed or its version cannot be read. */
    fun majorVersion(): Int? =
        runCatching { WebView.getCurrentWebViewPackage()?.versionName?.substringBefore('.')?.toIntOrNull() }
            .getOrNull()

    /** Mihon reads the version from a WebView's own user agent; the package gives the same number on any thread. */
    fun isOutdated(): Boolean = (majorVersion() ?: 0) < MINIMUM_VERSION

    /**
     * `CookieManager.getInstance` throws when no WebView package is installed, and a device may lack the feature
     * altogether: either way the page cannot open.
     */
    fun isAvailable(context: Context): Boolean {
        val cookies = runCatching { CookieManager.getInstance() }

        return cookies.isSuccess && context.packageManager.hasSystemFeature(PackageManager.FEATURE_WEBVIEW)
    }
}

@SuppressLint("SetJavaScriptEnabled")
fun WebView.setDefaultSettings() {
    with(settings) {
        javaScriptEnabled = true
        domStorageEnabled = true
        useWideViewPort = true
        loadWithOverviewMode = true
        cacheMode = WebSettings.LOAD_DEFAULT
        setSupportMultipleWindows(true)
        setSupportZoom(true)
        builtInZoomControls = true
        displayZoomControls = false
    }

    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
}

/** The HTML of the page shown, empty while there is none. */
suspend fun WebView.html(worker: CoroutineDispatcher = Dispatchers.Default): String {
    val quoted = suspendCancellableCoroutine { continuation ->
        evaluateJavascript("document.documentElement.outerHTML") { html -> continuation.resume(html.orEmpty()) }
    }

    return withContext(worker) { quoted.unquoted() }
}

/** The text in a JSON string, as `evaluateJavascript` hands one back; empty for the `null` of a page that has none. */
internal fun String.unquoted(): String = if (isEmpty()) "" else Json.decodeFromString<String?>(this).orEmpty()
