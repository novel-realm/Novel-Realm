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

/**
 * Opens the page at [address]. When the site shows a check in its place, [checks] get past it and the page opens
 * again, once, as `fetch` does.
 *
 * @throws BrowserCheckException when the check was not passed, or when the site shows it again
 */
internal suspend fun PluginBrowser.openThroughChecks(
    address: HttpUrl,
    options: BrowseOptions,
    checks: SiteChecks,
): BrowsedPage {
    val first = open(address, options)

    if (!first.isCheck) return first

    val check = SiteCheck(first.url.toHttpUrlOrNull() ?: address, options.userAgent)

    if (!checks.pass(check)) throw BrowserCheckException(first.url)

    val second = open(address, options)

    if (!second.isCheck) return second

    checks.didNotHelp(check)

    throw BrowserCheckException(second.url)
}
