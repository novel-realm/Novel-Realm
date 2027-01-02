package com.novelrealm.mobile.core.data.sheetreport

import com.novelrealm.mobile.core.data.extension.identity.isExtensionName

private val WEB_ROOTS = listOf("http://", "https://", "//")

/** What ends the host of an address: its path, or its query or fragment when it has none. */
private val PAGE_STARTS = charArrayOf('/', '?', '#')

/** What ends a line of text beside the control characters. */
private val LINE_ENDS = charArrayOf('\u2028', '\u2029')

/**
 * The address of the page [url] of [source] as the server keeps it, so that a page asked about or found in a report's
 * answer is named as the server names it. An extension of a repository gives its addresses in a form of its own, which
 * is kept as it is; a site of the app gives those of its pages, without the scheme and host the server strips.
 */
fun addressOf(source: String, url: String): String = if (isExtensionName(source)) url else pathOf(url)

/** Whether the server keeps a chapter of [source] listed at [url], rather than leave it out of its novel. */
internal fun isKept(source: String, url: String): Boolean = when {
    addressOf(source, url).length > SheetLimits.ADDRESS -> false
    isExtensionName(source) -> url.isNotBlank() && url.none { it.isISOControl() || it in LINE_ENDS }
    else -> true
}

private fun pathOf(url: String): String {
    val scheme = WEB_ROOTS.firstOrNull { url.startsWith(it, ignoreCase = true) } ?: return url
    val page = url.indexOfAny(PAGE_STARTS, scheme.length)

    return when {
        page < 0 -> "/"
        url[page] == '/' -> url.substring(page)
        else -> "/" + url.substring(page)
    }
}
