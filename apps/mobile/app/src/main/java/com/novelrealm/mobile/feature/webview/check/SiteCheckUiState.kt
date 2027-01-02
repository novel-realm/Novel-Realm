package com.novelrealm.mobile.feature.webview.check

import com.novelrealm.mobile.feature.webview.page.WebViewRoute
import com.novelrealm.mobile.feature.webview.page.WebViewUiState

/** The check of a site shown over the app: the [page] that holds it, null when no site asks for one. */
internal data class SiteCheckUiState(val page: WebViewUiState? = null)

/** The page at [url] as the request that met the check asked for it: with its [userAgent] and no other header. */
internal fun checkPage(url: String, userAgent: String) =
    WebViewUiState(WebViewRoute(url), url, title = null, userAgent, headers = emptyMap())
