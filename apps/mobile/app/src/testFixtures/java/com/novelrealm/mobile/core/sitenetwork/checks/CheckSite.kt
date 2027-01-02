package com.novelrealm.mobile.core.sitenetwork.checks

import com.novelrealm.mobile.core.data.extension.engine.ExtensionOffer
import com.novelrealm.mobile.core.data.extension.manager.ExtensionFiles
import com.novelrealm.mobile.core.data.extension.manager.InstalledExtension
import com.novelrealm.mobile.core.data.source.online.HttpSource
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

private const val SOCKET_TIMEOUT_MILLIS = 5_000
private const val LONGEST_HOLD_SECONDS = 15L

/**
 * A different loopback host per source. Only the extension sends X-Source. The hidden WebView receives a
 * clearance cookie only on [clearancePath], so a successful replay must carry the cookie back to the site.
 */
class CheckSite(number: Int, files: ExtensionFiles) {
    val host = "127.0.0.$number"
    val name = "Site $number"
    private val server = ServerSocket(0, 0, InetAddress.getByName(host))
    val address = "http://$host:${server.localPort}"
    val key = "test:site$number"
    val id = HttpSource.generateId(key)
    val requests = CopyOnWriteArrayList<String>()
    val browserVisits = CopyOnWriteArrayList<String>()
    val allowed: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val clearance = "cf_clearance=visit${server.localPort}"

    @Volatile
    var clearancePath: String? = null

    @Volatile
    private var gate: CountDownLatch? = null

    init {
        val offer = ExtensionOffer("site$number", name, "en", "1", "$address/source.js", site = address)
        val facts = """{"id":"${offer.id}","site":"$address"}"""

        files.keep(InstalledExtension(key, "test", "lnreader", offer, "", facts), """
            const { fetchText } = require('@libs/fetch');
            const load = path => fetchText('$address' + path, { headers: { 'X-Source': 'reader' } });
            exports.default = {
                id: '${offer.id}', site: '$address',
                async searchNovels(query, page) {
                    if (page > 1) return [];
                    const pageText = await load('/search');
                    return pageText.includes(query) ? [{ name: query, path: '/book' }] : [];
                },
                async parseNovel(path) {
                    if (!(await load(path))) return {};
                    return { name: 'Moon', chapters: [{ name: 'One', path: '/chapter' }] };
                },
                async parseChapter(path) { return await load(path); }
            };
        """.trimIndent())

        thread(isDaemon = true) {
            while (!server.isClosed) {
                val visit = runCatching { server.accept() }.getOrNull() ?: break

                thread(isDaemon = true) { serve(visit) }
            }
        }
    }

    fun holdBrowser() {
        gate = CountDownLatch(1)
    }

    fun releaseBrowser() {
        gate?.countDown()
    }

    fun close() {
        releaseBrowser()
        server.close()
    }

    private fun serve(visit: Socket) {
        try {
            visit.use { answer(it) }
        } catch (_: IOException) {
            // Chromium can abandon a spare connection or a favicon request when the WebView closes.
        }
    }

    private fun answer(socket: Socket) {
        socket.soTimeout = SOCKET_TIMEOUT_MILLIS

        val input = socket.getInputStream().bufferedReader()
        val path = input.readLine()?.split(' ')?.getOrNull(1) ?: return
        val headers = generateSequence { input.readLine() }.takeWhile { it.isNotBlank() }.toList()
        val source = headers.any { it.startsWith("X-Source:", ignoreCase = true) }

        if (source) {
            requests += path
        } else if (path != "/favicon.ico") {
            browserVisits += path
            gate?.await(LONGEST_HOLD_SECONDS, TimeUnit.SECONDS)
        }

        val cleared = path == clearancePath && headers.any { clearance in it }
        val page = if (source && path !in allowed && !cleared) "<title>Just a moment...</title>" else "<p>Moon</p>"
        val grant = if (!source && path == clearancePath) "Set-Cookie: $clearance; Path=/" else null
        val response = listOfNotNull("HTTP/1.1 200 OK", "Content-Type: text/html", "Cache-Control: no-store", grant,
            "Connection: close", "", page).joinToString("\r\n")

        socket.getOutputStream().write(response.encodeToByteArray())
    }
}
