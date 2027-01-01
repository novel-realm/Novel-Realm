package com.novelrealm.mobile.feature.webview.check

internal sealed interface SiteCheckAction {
    /** The page of the check holds [html] at [url]. */
    data class PageRead(val url: String, val html: String) : SiteCheckAction

    data object Leave : SiteCheckAction
}
