package com.novelrealm.mobile.core.data.source.http

import com.novelrealm.mobile.core.data.source.LoopbackSite
import com.novelrealm.mobile.core.sitenetwork.checks.CheckStep
import com.novelrealm.mobile.core.sitenetwork.checks.SiteCheck
import com.novelrealm.mobile.core.sitenetwork.checks.SiteChecks
import com.novelrealm.mobile.core.sitenetwork.sites.BrowserCheckException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Cache
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val CHECK_HTML = "<html><head><title>Just a moment...</title></head></html>"
private const val UNAVAILABLE = 503
private const val NOT_FOUND = 404

class CheckedCallsTest {

    @get:Rule
    val folder = TemporaryFolder()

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

    private class Step(override val needsMember: Boolean = true, private val action: () -> Boolean) : CheckStep {
        var useless = 0

        override suspend fun pass(check: SiteCheck): Boolean = action()

        override fun didNotHelp(check: SiteCheck) {
            useless++
        }
    }

    private fun send(vararg steps: CheckStep): Result<Pair<Int, String>> = runBlocking {
        val checks = SiteChecks(steps.toList(), this)

        runCatching { site.client.callThroughChecks(request, checks) { it.code to it.body.string() } }
    }

    @Test
    fun leavingAChapterStopsAReadEvenAfterTheHeadersArrived() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val finish = CountDownLatch(1)

        LoopbackSite { exchange ->
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, 10)
            exchange.responseBody.flush()
            finish.await(10, TimeUnit.SECONDS)
        }.use { slow ->
            val call = launch {
                val address = Request.Builder().url(slow.address("slow.test")).build()

                slow.client.callThroughChecks(address, SiteChecks(emptyList(), this)) {
                    started.complete(Unit)
                    it.body.string()
                }
            }

            try {
                withTimeout(2.seconds) {
                    started.await()
                    call.cancelAndJoin()
                }

                assertTrue(call.isCancelled)
            } finally {
                finish.countDown()
            }
        }
    }

    @After
    fun close() = site.close()

    @Test
    fun theRequestLeavesAgainOnceTheCheckIsPassedAndTheAnswerComesBackWhateverItsCode() {
        val answer = send(Step { true.also { cleared = true } })

        assertEquals(NOT_FOUND to "no such chapter", answer.getOrThrow())
        assertEquals(2, requests.get())
    }

    @Test
    fun aCheckThatComesBackAfterTheHiddenBrowserCanStillBePassedByTheMember() {
        val hidden = Step(needsMember = false) { true }
        val member = Step { true.also { cleared = true } }

        assertEquals(NOT_FOUND to "no such chapter", send(hidden, member).getOrThrow())
        assertEquals(3, requests.get())
        assertEquals(1, hidden.useless)
        assertEquals(0, member.useless)
    }

    @Test
    fun aCheckCachedAsASuccessfulPageDoesNotReplaceTheChapterOnReplay() = runBlocking {
        val checks = SiteChecks(listOf(Step(false) { true }), this)

        LoopbackSite { exchange ->
            val body = if (requests.incrementAndGet() == 1) CHECK_HTML else "Moon"

            exchange.responseHeaders.add("Cache-Control", "public, max-age=600")
            exchange.responseHeaders.add("Content-Type", "text/html")
            exchange.sendResponseHeaders(200, body.length.toLong())
            exchange.responseBody.write(body.toByteArray())
        }.use { cached ->
            Cache(folder.root, 1024 * 1024).use { cache ->
                val client = cached.client.newBuilder().cache(cache).build()
                val chapter = Request.Builder().url(cached.address("cached.test")).build()
                val text = client.callThroughChecks(chapter, checks) { it.body.string() }

                assertEquals("Moon", text)
                assertEquals(2, requests.get())
            }
        }
    }

    @Test
    fun aRequestWhoseBodyWasConsumedIsNeverRetried() = runBlocking {
        val body = object : RequestBody() {
            override fun contentType() = null

            override fun isOneShot() = true

            override fun writeTo(sink: BufferedSink) = Unit
        }

        val search = request.newBuilder().post(body).build()
        val checks = SiteChecks(listOf(Step { error("The form cannot be sent again") }), this)
        val result = runCatching { site.client.callThroughChecks(search, checks) { it.code } }

        assertTrue(result.exceptionOrNull() is BrowserCheckException)
        assertEquals(1, requests.get())
    }

    @Test
    fun theRequestFailsAsACheckWhenItIsNotPassed() {
        assertTrue(send(Step { false }).exceptionOrNull() is BrowserCheckException)
        assertEquals(1, requests.get())
    }

    @Test
    fun aCheckThatComesBackIsNotAskedTwice() {
        val member = Step { true }

        assertTrue(send(member).exceptionOrNull() is BrowserCheckException)
        assertEquals(2, requests.get())
        assertEquals(1, member.useless)
    }

    @Test
    fun aPageOfTheSiteAsksNothingOfTheMember() {
        cleared = true

        assertEquals(NOT_FOUND, send(Step { error("Nothing to pass") }).getOrThrow().first)
        assertEquals(1, requests.get())
    }
}
