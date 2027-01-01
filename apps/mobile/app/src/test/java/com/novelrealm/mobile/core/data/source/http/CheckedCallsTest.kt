package com.novelrealm.mobile.core.data.source.http

import com.novelrealm.mobile.core.data.source.LoopbackSite
import com.novelrealm.mobile.core.sitenetwork.checks.CheckStep
import com.novelrealm.mobile.core.sitenetwork.checks.SiteCheck
import com.novelrealm.mobile.core.sitenetwork.checks.SiteChecks
import com.novelrealm.mobile.core.sitenetwork.sites.BrowserCheckException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.runBlocking
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val CHECK_HTML = "<html><head><title>Just a moment...</title></head></html>"
private const val UNAVAILABLE = 503
private const val NOT_FOUND = 404

class CheckedCallsTest {

    private val requests = AtomicInteger()

    /** Whether the site takes the app for a browser that passed its check. */
    @Volatile
    private var cleared = false

    private val site = LoopbackSite { exchange ->
        val page = if (cleared) "no such chapter" else CHECK_HTML

        requests.incrementAndGet()
        exchange.responseHeaders.add("Content-Type", "text/html")
        exchange.sendResponseHeaders(if (cleared) NOT_FOUND else UNAVAILABLE, page.length.toLong())
        exchange.responseBody.write(page.toByteArray())
    }

    private val request = Request.Builder().url(site.address("novels.example")).build()

    /** The member, who does [action] when a check is shown to them. */
    private class Member(private val action: () -> Boolean) : CheckStep {
        var useless = 0

        override suspend fun pass(check: SiteCheck): Boolean = action()

        override fun didNotHelp(check: SiteCheck) {
            useless++
        }
    }

    private fun send(member: Member): Result<Pair<Int, String>> = runBlocking {
        val checks = SiteChecks(listOf(member), CoroutineScope(coroutineContext))

        runCatching { site.client.callThroughChecks(request, checks).use { it.code to it.body.string() } }
    }

    @After
    fun close() = site.close()

    @Test
    fun theRequestLeavesAgainOnceTheCheckIsPassedAndTheAnswerComesBackWhateverItsCode() {
        val answer = send(Member { true.also { cleared = true } })

        assertEquals(NOT_FOUND to "no such chapter", answer.getOrThrow())
        assertEquals(2, requests.get())
    }

    @Test
    fun theRequestFailsAsACheckWhenItIsNotPassed() {
        assertTrue(send(Member { false }).exceptionOrNull() is BrowserCheckException)
        assertEquals(1, requests.get())
    }

    @Test
    fun aCheckThatComesBackIsNotAskedTwice() {
        val member = Member { true }

        assertTrue(send(member).exceptionOrNull() is BrowserCheckException)
        assertEquals(2, requests.get())
        assertEquals(1, member.useless)
    }

    @Test
    fun aPageOfTheSiteAsksNothingOfTheMember() {
        cleared = true

        assertEquals(NOT_FOUND, send(Member { error("Nothing to pass") }).getOrThrow().first)
        assertEquals(1, requests.get())
    }
}
