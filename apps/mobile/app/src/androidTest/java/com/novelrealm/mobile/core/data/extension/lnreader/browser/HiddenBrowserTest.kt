package com.novelrealm.mobile.core.data.extension.lnreader.browser

import android.webkit.WebView
import androidx.test.platform.app.InstrumentationRegistry
import com.novelrealm.mobile.core.data.source.http.HttpException
import com.novelrealm.mobile.core.sitenetwork.webview.setDefaultSettings
import com.novelrealm.mobile.core.sitenetwork.webview.setUserAgent
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTimedValue
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

private const val BUILT = """<title>Moon</title><ul id="list"></ul><script>
    setTimeout(() => { document.getElementById('list').innerHTML = '<li>Chapter 1</li>'; }, 600);
</script>"""

private const val CHECK = "<title>Just a moment...</title><p>Checking your browser</p>"

class HiddenBrowserTest {

    private val site = ServerSocket(0, 0, InetAddress.getByName("127.0.0.1"))

    private val browser = HiddenBrowser { userAgent ->
        WebView(InstrumentationRegistry.getInstrumentation().targetContext).apply {
            setDefaultSettings()
            setUserAgent(userAgent ?: "Novel Realm")
        }
    }

    init {
        thread(isDaemon = true) {
            runCatching { while (true) answer() }
        }
    }

    @After
    fun closeTheSite() = site.close()

    private fun answer() = site.accept().use { visit ->
        val path = visit.getInputStream().bufferedReader().readLine().orEmpty().split(' ').getOrElse(1) { "/" }

        val (status, body) = when (path) {
            "/busy" -> "503 Service Unavailable" to "<p>Come back later</p>"
            "/built" -> "200 OK" to BUILT
            "/check" -> "403 Forbidden\r\ncf-mitigated: challenge" to CHECK
            "/away" -> "302 Found\r\nLocation: http://localhost:${site.localPort}/built" to ""
            else -> "404 Not Found" to ""
        }

        visit.getOutputStream().write("HTTP/1.1 $status\r\nContent-Type: text/html\r\nConnection: close\r\n\r\n$body"
            .encodeToByteArray())
    }

    private fun open(path: String, options: BrowseOptions = BrowseOptions()): BrowsedPage =
        runBlocking { browser.open("http://127.0.0.1:${site.localPort}$path".toHttpUrl(), options) }

    @Test
    fun aPageIsGivenOnceItsScriptsBuiltWhatTheProgramWaitsFor() {
        val page = open("/built", BrowseOptions(waitForSelector = "#list li"))

        assertEquals(true to "Moon", page.ok to page.title)
        assertTrue(page.html, "<li>Chapter 1</li>" in page.html)
    }

    @Test
    fun aPageThatNeverShowsItIsGivenAsItIsAtTheEndOfTheWait() {
        val page = open("/built", BrowseOptions(waitForSelector = ".none", timeoutMs = 1500))

        assertEquals(false to "Moon", page.ok to page.title)
    }

    @Test
    fun aCheckIsLeftAtOnceRatherThanWaitedFor() {
        val (page, time) = measureTimedValue { open("/check", BrowseOptions(waitForSelector = "#list li")) }

        assertTrue(page.isCheck)
        assertTrue("$time", time < 10.seconds)
    }

    @Test
    fun anErrorPageCannotBecomeTheTextOfAChapter() {
        val error = assertThrows(HttpException::class.java) { open("/busy") }
        val selected = assertThrows(HttpException::class.java) {
            open("/busy", BrowseOptions(waitForSelector = "p"))
        }

        assertEquals(503, error.code)
        assertEquals(503, selected.code)
    }

    @Test
    fun aPageThatLeadsToAnotherSiteIsNotFollowed() {
        assertThrows(IllegalStateException::class.java) { open("/away") }
    }
}
