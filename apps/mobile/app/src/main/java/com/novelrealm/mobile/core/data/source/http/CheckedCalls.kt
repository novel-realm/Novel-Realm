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

/** Reads an extension response, preserving its HTTP status and cancelling a slow read with the caller. */
suspend fun <T> OkHttpClient.callThroughChecks(
    request: Request,
    checks: SiteChecks,
    reading: CoroutineDispatcher = Dispatchers.IO,
    read: (Response) -> T,
): T {
    val (call, response) = checkedResponse(request, checks, reading)

    return response.use { call.readOn(reading) { read(it) } }
}

/**
 * The caller owns the final response. A check must be closed before waiting for a browser, outside the call timeout.
 * A site can return its check with 200 and a cache lifetime: a replay must reach the site.
 */
internal suspend fun OkHttpClient.checkedResponse(
    request: Request,
    checks: SiteChecks,
    reading: CoroutineDispatcher = Dispatchers.IO,
): Pair<Call, Response> {
    val attempt = checks.Attempt()
    val first = request.newBuilder().tag(SiteChecks::class.java, checks).build()
    var next = first

    while (true) {
        val call = newCall(next)
        val response = call.await()
        val check = runCatching { call.readOn(reading) { response.siteCheck() } }
            .onFailure { response.close() }.getOrThrow() ?: return call to response

        response.close()

        if (request.body?.isOneShot() == true || !attempt.pass(check)) {
            throw BrowserCheckException(check.url.toString())
        }

        next = first.newBuilder().addHeader("Cache-Control", "no-cache").build()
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
