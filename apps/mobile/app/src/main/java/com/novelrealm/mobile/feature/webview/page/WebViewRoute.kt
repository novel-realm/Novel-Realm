package com.novelrealm.mobile.feature.webview.page

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/**
 * A page of a site, opened as its source [sourceId] would open it, Mihon's `WebViewScreen`; [title] stands in the bar
 * until the page has its own.
 */
@Serializable
data class WebViewRoute(val url: String, val title: String? = null, val sourceId: Long? = null) : NavKey

data class WebViewNavigation(val onBack: () -> Unit)
