package com.novelrealm.mobile.core.data.extension.lnreader.browser

import com.novelrealm.mobile.core.sitenetwork.checks.SiteCheck
import com.novelrealm.mobile.core.sitenetwork.checks.SiteChecks
import com.novelrealm.mobile.core.sitenetwork.sites.BrowserCheckException
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

private const val DEFAULT_WAIT = 15_000L
private const val DEFAULT_SETTLE = 300L

/** What a program asks of a page only a browser builds: an element to wait for, how long, and the rest after it. */
@Serializable
internal data class BrowseOptions(
    val waitForSelector: String? = null,
    val timeoutMs: Long = DEFAULT_WAIT,
    val settleMs: Long = DEFAULT_SETTLE,
    val userAgent: String? = null,
)

/** The page as the browser holds it, [ok] once its element is there; [isCheck] when the site shows a check instead. */
@Serializable
internal data class BrowsedPage(
    val ok: Boolean,
    val url: String,
    val html: String,
    val title: String,
    @Transient val isCheck: Boolean = false,
)

/** The browser of `fetchViaWebview`: it opens a page of the site of the program out of sight of the member. */
internal fun interface PluginBrowser {

    /** The page at [address] once its element is there. A check is given back as soon as it shows, never waited on. */
    suspend fun open(address: HttpUrl, options: BrowseOptions): BrowsedPage
}

/** Reopens the same page with its original options after each successful check. */
internal suspend fun PluginBrowser.openThroughChecks(
    address: HttpUrl,
    options: BrowseOptions,
    checks: SiteChecks,
): BrowsedPage {
    val attempt = checks.Attempt()

    while (true) {
        val page = open(address, options)

        if (!page.isCheck) return page

        val check = SiteCheck(page.url.toHttpUrlOrNull() ?: address, options.userAgent)

        if (!attempt.pass(check)) throw BrowserCheckException(check.url.toString())
    }
}
