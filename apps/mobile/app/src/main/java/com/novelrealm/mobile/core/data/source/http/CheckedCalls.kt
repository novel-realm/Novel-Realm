package com.novelrealm.mobile.core.data.source.http

import com.novelrealm.mobile.core.sitenetwork.checks.SiteCheck
import com.novelrealm.mobile.core.sitenetwork.checks.SiteChecks
import com.novelrealm.mobile.core.sitenetwork.checks.siteCheck
import com.novelrealm.mobile.core.sitenetwork.sites.BrowserCheckException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/**
 * Sends [request] as an extension does: the answer comes back whatever its code. When the site answers with a check in
 * place of the page, [checks] get past it and the request leaves again, once.
 *
 * @throws BrowserCheckException when the check was not passed, or when the site answers with it again
 */
suspend fun OkHttpClient.callThroughChecks(request: Request, checks: SiteChecks): Response {
    val first = newCall(request).await()
    val check = first.takeCheck() ?: return first

    if (!checks.pass(check)) throw BrowserCheckException(check.url.toString())

    val second = newCall(request).await()
    val again = second.takeCheck() ?: return second

    checks.didNotHelp(again)

    throw BrowserCheckException(again.url.toString())
}

/** The check this answer is, the answer then closed. */
private suspend fun Response.takeCheck(): SiteCheck? =
    runCatching { withContext(Dispatchers.IO) { siteCheck() } }.onFailure { close() }.getOrThrow()?.also { close() }
