package com.novelrealm.mobile.core.data.source.http

import com.novelrealm.mobile.core.sitenetwork.checks.SiteChecks
import com.novelrealm.mobile.core.sitenetwork.checks.siteCheck
import com.novelrealm.mobile.core.sitenetwork.sites.BrowserCheckException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.supervisorScope
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/**
 * Sends [request] and lets [read] consume the answer whatever its code. When the site answers with a check in
 * place of the page, [checks] get past it and the request leaves again, once.
 *
 * @throws BrowserCheckException when the check was not passed, or when the site answers with it again
 */
suspend fun <T> OkHttpClient.callThroughChecks(
    request: Request,
    checks: SiteChecks,
    reading: CoroutineDispatcher = Dispatchers.IO,
    read: (Response) -> T,
): T {
    var retried = false

    while (true) {
        val call = newCall(request)
        val check = call.await().use { response ->
            call.readOn(reading) { response.siteCheck() } ?: return call.readOn(reading) { read(response) }
        }

        if (retried) checks.didNotHelp(check)

        if (retried || !checks.pass(check)) throw BrowserCheckException(check.url.toString())

        retried = true
    }
}

// Once the headers arrive, the cancellation of await no longer reaches the socket. Reading either the head of the
// page or the rest of it can still be waiting for the site when the reader leaves.
private suspend fun <T> Call.readOn(dispatcher: CoroutineDispatcher, block: () -> T): T = supervisorScope {
    val reading = async(dispatcher) { block() }

    try {
        reading.await()
    } catch (stop: CancellationException) {
        this@readOn.cancel()

        throw stop
    }
}
