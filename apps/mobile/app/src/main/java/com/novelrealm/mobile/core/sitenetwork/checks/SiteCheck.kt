package com.novelrealm.mobile.core.sitenetwork.checks

import com.novelrealm.mobile.core.sitenetwork.cloudflare.isChallenge
import okhttp3.HttpUrl
import okhttp3.Response

/** Far more than the head of a check, which holds what tells it from a page of the site. */
private const val HEAD_BYTES = 64L * 1024

private val PAGE_TYPES = setOf("html", "xhtml+xml")

/**
 * A check a site answered with in place of the page asked for: the address [url] that shows it in a browser, and the
 * [userAgent] of the request, since a site ties what it grants to the browser that earned it.
 */
data class SiteCheck(val url: HttpUrl, val userAgent: String?, val referer: String? = null)

/**
 * The check this answer is, null when it is the page asked for or another failure. The answer stays whole for its
 * reader. A browser opens an address with GET alone, so what met the check with another method is met again at the
 * root of the site. Reads the network: not for the main thread.
 */
fun Response.siteCheck(): SiteCheck? {
    val check = isChallenge(this) || holdsPage() && isCheckPage(peekBody(HEAD_BYTES).string())
    val address = if (request.method == "GET") request.url else request.url.newBuilder("/")?.build()

    return address?.takeIf { check }?.let { SiteCheck(it, request.header("User-Agent"), request.header("Referer")) }
}

private fun Response.holdsPage(): Boolean = body.contentType()?.let { it.subtype in PAGE_TYPES } ?: true
