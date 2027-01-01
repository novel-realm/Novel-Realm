package com.novelrealm.mobile.core.sitenetwork.checks

import androidx.test.platform.app.InstrumentationRegistry
import com.novelrealm.mobile.core.data.source.http.call
import com.novelrealm.mobile.core.data.source.http.callThroughChecks
import com.novelrealm.mobile.core.sitenetwork.sites.SiteNetwork
import com.novelrealm.mobile.core.sitenetwork.sites.SiteNetworkConfig
import com.novelrealm.mobile.core.sitenetwork.sites.SiteUserAgent
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val CHECK = "403 Forbidden\r\nServer: cloudflare\r\ncf-mitigated: challenge"
private const val BROWSER = "NovelRealmTest/1.0"

/** A local site that hands a cookie to the hidden WebView on the second visit, except at /manual. */
class SiteChecksTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @get:Rule
    val folder = TemporaryFolder(context.cacheDir)

    private val network by lazy {
        SiteNetwork(SiteNetworkConfig(context, folder.root, null, SiteUserAgent({ 150 })))
    }

    private val site = ServerSocket(0, 0, InetAddress.getByName("127.0.0.1"))
    private val visits = CopyOnWriteArrayList<String>()
    private val cookie = "cf_clearance=visit${site.localPort}"

    // Chromium can leave a connection idle or close a favicon request while OkHttp reopens the chapter.
    init {
        thread(isDaemon = true) {
            while (!site.isClosed) {
                val socket = runCatching { site.accept() }.getOrNull() ?: break

                thread(isDaemon = true) { runCatching { answer(socket) } }
            }
        }
    }

    private fun request(path: String) = Request.Builder().url("http://127.0.0.1:${site.localPort}/$path")
        .header("User-Agent", BROWSER).build()

    private fun answer(visit: Socket) = visit.use { socket ->
        socket.soTimeout = 5000


        val input = socket.getInputStream().bufferedReader()
        val path = input.readLine()?.split(' ')?.getOrNull(1) ?: return@use
        val headers = generateSequence { input.readLine() }.takeWhile { it.isNotBlank() }.toList()
        val browser = headers.firstOrNull { it.startsWith("User-Agent:", true) }?.substringAfter(": ")

        if (path != "/favicon.ico") visits += "$path $browser"

        val status = when {
            path == "/favicon.ico" -> "404 Not Found"
            path == "/manual" -> "200 OK"
            headers.any { cookie in it } -> "200 OK"
            visits.size == 2 -> "200 OK\r\nSet-Cookie: $cookie; Path=/"
            else -> CHECK
        }

        val html = if (status == CHECK) "<title>Just a moment...</title>" else "<p>Moon</p>"

        socket.getOutputStream().write(("HTTP/1.1 $status\r\nContent-Type: text/html\r\nCache-Control: no-store\r\n" +
            "Connection: close\r\n\r\n$html").encodeToByteArray())
    }

    @After
    fun close() {
        site.close()
        network.cookieJar.remove(request("").url, listOf("cf_clearance"), 0)
        network.client.cache?.close()
    }

    @Test
    fun anExtensionReadsItsChapterOnceTheHiddenBrowserHasTheCookie() = runBlocking {
        val member = MemberCheckStore(network.cookieJar) { error("The browser already passed the check") }
        val checks = SiteChecks(listOf(network.hiddenCheck, member), this)
        val text = network.extensionClient.callThroughChecks(request("chapter"), checks) { it.body.string() }

        assertEquals("<p>Moon</p>", text)
        assertEquals(List(3) { "/chapter $BROWSER" }, visits)
    }

    @Test
    fun aCoverOfAnExtensionCanEarnTheSameCookieWithoutAPageOnScreen() {
        val cover = network.extensionClient.newCall(request("cover")).execute().use { it.body.string() }

        assertEquals("<p>Moon</p>", cover)
        assertEquals(List(3) { "/cover $BROWSER" }, visits)
    }

    @Test
    fun aSourceWaitsForTheMemberAndReplaysTheRequestThatAskedForTheCheck() = runBlocking {
        val member = MemberCheckStore(network.cookieJar) { true }
        val checks = SiteChecks(listOf(network.hiddenCheck, member), this)
        var calls = 0
        val source = network.sourceClient(checks).newBuilder().addInterceptor { chain ->
            val first = ++calls == 1

            Response.Builder().request(if (first) request("manual") else chain.request())
                .protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body((if (first) "<title>Just a moment...</title>" else chain.request().url.encodedPath)
                    .toResponseBody()).build()
        }.build()

        val original = Request.Builder().url("https://novels.example/chapter/1").build()
        val chapter = async { source.call(original).use { it.body.string() } }
        val page = withTimeout(10.seconds) { member.shown.filterNotNull().first() }

        assertEquals(listOf("/manual $BROWSER"), visits)
        assertEquals(request("manual").url, page.check.url)

        page.onPage(page.check.url.toString(), "<p>Moon</p>")

        assertEquals("/chapter/1", chapter.await())
        assertNull(member.shown.value)
        assertEquals(2, calls)
    }
}
