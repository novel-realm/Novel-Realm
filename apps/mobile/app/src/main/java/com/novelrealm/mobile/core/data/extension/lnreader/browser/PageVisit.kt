package com.novelrealm.mobile.core.data.extension.lnreader.browser

import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import com.novelrealm.mobile.core.data.source.http.HttpException
import java.io.IOException
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** How long the browser leaves the page alone between two looks at it. */
private val LOOK_EVERY = 200.milliseconds

/** The header Cloudflare puts on its checks. */
private const val CHECK_HEADER = "cf-mitigated"

/** The visit of the page at [asked], which stays on its site as in LNReader. */
internal class PageVisit(private val asked: HttpUrl) : WebViewClient() {

    private val check = CompletableDeferred<Boolean>()

    var failure: HttpException? = null
        private set

    /**
     * Whether the site answered with a check, told without waiting for the next look.
     *
     * @throws IOException when the page did not load
     */
    suspend fun metCheck(): Boolean = withTimeoutOrNull(LOOK_EVERY) { check.await() } ?: false

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        val leaves = !request.url.toString().toHttpUrlOrNull().isOn(asked)

        if (leaves && request.isForMainFrame) {
            check.completeExceptionally(IllegalStateException("The page leads to another site, ${request.url}"))
        }

        return leaves
    }

    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
        if (request.isForMainFrame) check.completeExceptionally(IOException(error.description?.toString()))
    }

    override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, answer: WebResourceResponse) {
        val isCheck = answer.responseHeaders.orEmpty().keys.any { it.equals(CHECK_HEADER, ignoreCase = true) }

        if (!request.isForMainFrame) return

        if (isCheck) check.complete(true)
        else failure = HttpException(answer.statusCode, request.url.toString())
    }
}

private fun HttpUrl?.isOn(other: HttpUrl): Boolean =
    this != null && scheme == other.scheme && host == other.host && port == other.port
