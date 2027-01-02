package com.novelrealm.mobile.core.data.extension.lnreader.browser

import android.webkit.WebView
import com.novelrealm.mobile.core.sitenetwork.checks.isCheckPage
import com.novelrealm.mobile.core.sitenetwork.webview.html
import java.net.HttpURLConnection.HTTP_INTERNAL_ERROR
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.HttpUrl

/** What the page shows at a glance: whether it is whole, and whether the element waited for is there with a text. */
@Serializable
private data class Glance(val isLoaded: Boolean, val isFound: Boolean, val url: String, val title: String)

/**
 * The browser of LNReader's `HiddenWebViewHost`, one page at a time. A page that turns out to be a check of the site is
 * left at once: nothing here waits for a check to end by itself, only the member passes one.
 */
internal class HiddenBrowser(
    private val main: CoroutineDispatcher = Dispatchers.Main,
    private val newWebView: (userAgent: String?) -> WebView,
) : PluginBrowser {

    private val turn = Mutex()

    override suspend fun open(address: HttpUrl, options: BrowseOptions): BrowsedPage = turn.withLock {
        withContext(main) {
            val view = newWebView(options.userAgent)
            val visit = PageVisit(address)

            view.webViewClient = visit

            try {
                view.loadUrl(address.toString())

                val page = withTimeoutOrNull(options.timeoutMs.milliseconds) { awaitPage(view, visit, options) }
                    ?: view.page(isWhole = false)

                val failure = visit.failure?.takeIf {
                    it.code >= HTTP_INTERNAL_ERROR || options.waitForSelector.isNullOrEmpty()
                }

                if (!page.isCheck && failure != null) throw failure

                page
            } finally {
                view.stopLoading()
                view.destroy()
            }
        }
    }

    private suspend fun awaitPage(view: WebView, visit: PageVisit, options: BrowseOptions): BrowsedPage {
        var last: Glance? = null

        while (!visit.metCheck()) {
            val glance = view.glance(options.waitForSelector)
            val isWhole = glance.isLoaded && glance.isFound

            if (isWhole) delay(options.settleMs.milliseconds)

            // The page is read again only when it changed: it can be long, and a glance is not.
            val page = if (isWhole || glance != last) view.page(isWhole) else null

            if (page != null && (isWhole || page.isCheck)) return page

            last = glance
        }

        return BrowsedPage(ok = false, view.url.orEmpty(), html = "", title = "", isCheck = true)
    }
}

private suspend fun WebView.page(isWhole: Boolean): BrowsedPage {
    val html = html()

    return BrowsedPage(isWhole, url.orEmpty(), html, title.orEmpty(), isCheckPage(html))
}

private suspend fun WebView.glance(selector: String?): Glance {
    val script = """
        (function (wanted) {
            var isFound = !wanted || Array.prototype.some.call(document.querySelectorAll(wanted), function (element) {
                return (element.textContent || '').trim().length > 0;
            });

            return {
                isLoaded: document.readyState === 'complete' && location.href !== 'about:blank',
                isFound: isFound, url: location.href, title: document.title
            };
        })(${selector?.let(::JsonPrimitive) ?: "null"})
    """

    val answer = suspendCancellableCoroutine { next -> evaluateJavascript(script) { next.resume(it) } }

    return checkNotNull(Json.decodeFromString<Glance?>(answer)) { "The page cannot be read" }
}
