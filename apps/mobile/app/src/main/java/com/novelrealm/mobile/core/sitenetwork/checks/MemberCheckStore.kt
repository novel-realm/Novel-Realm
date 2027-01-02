package com.novelrealm.mobile.core.sitenetwork.checks

import android.os.SystemClock
import com.novelrealm.mobile.core.sitenetwork.cloudflare.clearance
import com.novelrealm.mobile.core.sitenetwork.cloudflare.isCleared
import com.novelrealm.mobile.core.sitenetwork.webview.AndroidCookieJar
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

private const val WWW = "www."

/** As LNReader: a check shown this long without being passed is not passed, and one left waits as long to be shown. */
private val LONGEST_CHECK = 5.minutes
private val REST = 5.minutes

/** A [check] shown to the member, until [answer] tells whether they passed it. */
class ShownCheck internal constructor(
    val check: SiteCheck,
    private val isPassed: suspend (html: String?) -> Boolean,
    private val answer: CompletableDeferred<Boolean>,
) {
    /**
     * What the page of the check holds now, [html] at [url]. As in LNReader, the check is passed once the site shows
     * something else there; the clearance Cloudflare grants says so a moment before.
     */
    suspend fun onPage(url: String, html: String) {
        val onSite = url.toHttpUrlOrNull()?.site == check.url.site

        if (isPassed(html.takeIf { onSite })) answer.complete(true)
    }

    fun leave() {
        answer.complete(false)
    }
}

private val HttpUrl.site: String get() = host.removePrefix(WWW)

/**
 * Shows the member the page of a site that asks for a check, one site at a time, and waits for them to pass it. Out
 * of sight of the member, when [canShow] is false, nothing is shown and the check is not passed. A site whose check
 * they left, or whose check did not help, is not shown again for five minutes, as in LNReader: its other requests
 * would each open the page.
 */
class MemberCheckStore(
    private val cookies: AndroidCookieJar,
    private val clock: () -> Long = SystemClock::elapsedRealtime,
    private val reading: CoroutineDispatcher = Dispatchers.Default,
    private val canShow: () -> Boolean,
) : CheckStep {

    private val turn = Mutex()
    private val restUntil = ConcurrentHashMap<String, Long>()
    private val current = MutableStateFlow<ShownCheck?>(null)

    /** The check to show, null when no site asks for one. */
    val shown: StateFlow<ShownCheck?> = current.asStateFlow()

    override val needsMember: Boolean get() = true

    override suspend fun pass(check: SiteCheck): Boolean =
        mayShow(check) && turn.withLock { mayShow(check) && show(check) }

    override fun didNotHelp(check: SiteCheck) {
        restUntil[check.url.host] = clock() + REST.inWholeMilliseconds
    }

    private fun mayShow(check: SiteCheck) = canShow() && clock() >= (restUntil[check.url.host] ?: 0L)

    /** Whether [html], that of the page the site shows now, is no longer a check; a page can be long to read. */
    private suspend fun isPassed(html: String?) = html != null && withContext(reading) { !isCheckPage(html) }

    private suspend fun show(check: SiteCheck): Boolean {
        val before = cookies.clearance(check.url)
        val answer = CompletableDeferred<Boolean>()

        current.value = ShownCheck(check, { html -> isPassed(html) || cookies.isCleared(check.url, before) }, answer)

        val passed = try {
            withTimeoutOrNull(LONGEST_CHECK) { answer.await() } == true
        } finally {
            current.value = null
        }

        if (!passed) didNotHelp(check)

        return passed
    }
}
