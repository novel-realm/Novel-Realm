package com.novelrealm.mobile.feature.webview.page

/**
 * The page the WebView shows, [url] and [title] following it from link to link, and what it is opened with: the
 * headers the source of [route] sends, which only that site receives, null until they are known, and the user agent of
 * the sites.
 * [challenge] is up while the page is a Cloudflare check.
 */
internal data class WebViewUiState(
    val route: WebViewRoute,
    val url: String,
    val title: String?,
    val userAgent: String,
    val headers: Map<String, String>? = null,
    val challenge: Boolean = false,
)
