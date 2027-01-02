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
 * app/src/main/java/eu/kanade/presentation/webview/WebViewScreenContent.kt
 * Modified for Novel Realm.
 */
package com.novelrealm.mobile.feature.webview.page

import android.graphics.Bitmap
import android.os.Bundle
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import com.novelrealm.mobile.BuildConfig
import com.novelrealm.mobile.core.sitenetwork.checks.isCloudflarePage
import com.novelrealm.mobile.core.sitenetwork.webview.html
import com.novelrealm.mobile.core.sitenetwork.webview.setDefaultSettings
import com.novelrealm.mobile.core.sitenetwork.webview.setUserAgent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class WebPageEvents(
    val onPage: (url: String, title: String?) -> Unit,
    val onChecked: (challenge: Boolean) -> Unit,
    val onRendererGone: () -> Unit,
)

/**
 * The page the WebView shows, and what it kept of itself for the next one: the activity is built again on a rotation
 * or a switch to the dark theme, where Mihon's WebView activity declares those changes its own to keep its page.
 */
@Stable
internal class WebPageState(private var saved: Bundle? = null) {
    var loading by mutableStateOf(true)
        private set

    var canGoBack by mutableStateOf(false)
        private set

    var canGoForward by mutableStateOf(false)
        private set

    private var view: WebView? = null

    // Chromium shows a page of its own in place of one it could not load, under the address asked for.
    private var failed = false

    fun back() {
        view?.takeIf { it.canGoBack() }?.goBack()
    }

    fun forward() {
        view?.takeIf { it.canGoForward() }?.goForward()
    }

    fun reload() {
        view?.reload()
    }

    /** The address and the HTML of the page, null while it loads and when it could not. */
    suspend fun content(): Pair<String, String>? {
        val webView = view?.takeUnless { loading || failed }

        return webView?.url?.let { it to webView.html() }
    }

    internal fun attach(webView: WebView?) {
        view = webView
    }

    /** Gives [webView] the pages, the history and the forms the last one kept, or opens [url] when none did. */
    internal fun open(webView: WebView, url: String, headers: Map<String, String>) {
        val restored = saved?.let(webView::restoreState)

        saved = null

        if (restored == null) webView.loadUrl(url, headers)
    }

    /** What the WebView keeps of itself for the one built after the activity, through the state the activity saves. */
    internal fun save(): Bundle? = view?.let { webView -> Bundle().also(webView::saveState) } ?: saved

    internal fun onError() {
        failed = true
    }

    internal fun onStarted(webView: WebView) {
        failed = false
        follow(webView, loading = true)
    }

    internal fun follow(webView: WebView, loading: Boolean = this.loading) {
        this.loading = loading
        canGoBack = webView.canGoBack()
        canGoForward = webView.canGoForward()
    }
}

@Composable
internal fun rememberWebPageState(): WebPageState = rememberSaveable(saver = WebPageSaver) { WebPageState() }

private val WebPageSaver = Saver<WebPageState, Bundle>(save = { it.save() }, restore = { WebPageState(it) })

/**
 * Mihon's WebView, as its screen sets it: the sites' settings, the user agent of the source, the page opened with the
 * source's headers, and the links of the same site followed with them. Popups open in place, as Mihon has no tabs.
 */
@Composable
internal fun WebPage(page: WebPageState, state: WebViewUiState, events: WebPageEvents, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()

    AndroidView(
        factory = { context ->
            WebView(context).apply {
                setDefaultSettings()
                settings.setSupportMultipleWindows(false)
                setUserAgent(state.headers?.userAgent() ?: state.userAgent)
                webViewClient = PageClient(page, state, events, scope)
                webChromeClient = TitleClient(events)

                if (BuildConfig.DEBUG) WebView.setWebContentsDebuggingEnabled(true)

                page.attach(this)
                page.open(this, state.url, state.headersFor(state.url))
            }
        },
        modifier = modifier,
        onRelease = { webView ->
            page.attach(null)
            webView.destroy()
        },
    )
}

private class PageClient(
    private val page: WebPageState,
    private val state: WebViewUiState,
    private val events: WebPageEvents,
    private val scope: CoroutineScope,
) : WebViewClient() {

    override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
        page.onStarted(view)
        url?.let { events.onPage(it, null) }
    }

    override fun onPageFinished(view: WebView, url: String?) {
        page.follow(view, loading = false)
        url?.let { events.onPage(it, view.title) }
        scope.launch { events.onChecked(view.holdsCloudflare()) }
    }

    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
        if (request.isForMainFrame) page.onError()
    }

    override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
        page.follow(view)
        url?.let { events.onPage(it, view.title) }
    }

    // As Mihon, a link of the source's own site loads again with its headers, unless it is the page already shown,
    // which would load forever; here only in the page itself too, so that no frame takes the whole page over.
    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        val url = request.url.toString()
        val headers = state.headersFor(url)

        return when {
            request.url.scheme == "intent" -> true
            !request.isForMainFrame || headers.isEmpty() || url == view.url -> false
            else -> {
                view.loadUrl(url, headers)

                true
            }
        }
    }

    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
        page.attach(null)
        events.onRendererGone()

        return true
    }
}

private class TitleClient(private val events: WebPageEvents) : WebChromeClient() {
    override fun onReceivedTitle(view: WebView, title: String?) {
        view.url?.let { events.onPage(it, title) }
    }
}

/** The headers of the source of the route's site, for an address on that site, none elsewhere. */
private fun WebViewUiState.headersFor(url: String): Map<String, String> =
    headers.takeIf { url.toUri().host == route.url.toUri().host }.orEmpty()

private fun Map<String, String>.userAgent(): String? = entries.firstOrNull { it.key.equals("User-Agent", true) }?.value

private suspend fun WebView.holdsCloudflare(worker: CoroutineDispatcher = Dispatchers.Default): Boolean {
    val html = html()

    return withContext(worker) { isCloudflarePage(html) }
}
