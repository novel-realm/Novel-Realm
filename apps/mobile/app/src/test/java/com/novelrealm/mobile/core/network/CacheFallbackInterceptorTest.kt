package com.novelrealm.mobile.core.network

import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.InetAddress
import java.net.ServerSocket
import java.util.zip.GZIPOutputStream
import kotlin.concurrent.thread
import okhttp3.Cache
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val CHAPTER = """{"id": 7, "content": "Once upon a time"}"""

private const val KEPT = "max-age=0, private"

/** Each test runs a real OkHttp cache against a real socket, which answers once and then closes, as a lost network. */
class CacheFallbackInterceptorTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun client(cacheFolder: File) = OkHttpClient.Builder()
        .cache(Cache(cacheFolder, CACHE_BYTES))
        .addInterceptor(CacheFallbackInterceptor())
        .build()

    @Test
    fun aKeptAnswerStandsInForTheServerOnceTheNetworkIsGone() {
        val client = client(folder.newFolder())
        val server = OneAnswerServer(KEPT)

        client.get(server.url).close()
        server.close()

        client.get(server.url).use { offline ->
            assertEquals(CHAPTER, offline.body.string())
            assertNotNull(offline.cacheResponse)
        }
    }

    /** OkHttp never serves a `no-cache` answer without the network, and keeps no `no-store` one at all. */
    @Test
    fun anAnswerTheServerForbidsToServeStaleFailsAsTheNetworkDid() {
        for (cacheControl in listOf("no-cache, private", "no-cache, no-store, max-age=0, must-revalidate")) {
            val client = client(folder.newFolder())
            val server = OneAnswerServer(cacheControl)

            client.get(server.url).close()
            server.close()

            assertThrows(cacheControl, ConnectException::class.java) { client.get(server.url) }
        }
    }

    @Test
    fun withNothingKeptTheFailureOfTheNetworkIsThrownAsItCame() {
        val server = OneAnswerServer(KEPT).apply { close() }

        assertThrows(ConnectException::class.java) { client(folder.newFolder()).get(server.url) }
    }

    @Test
    fun aWebPageInPlaceOfTheAnswerIsAFailureOfTheNetwork() {
        val client = client(folder.newFolder())
        val api = OneAnswerServer(KEPT)
        client.get(api.url).close()
        api.close()

        val portal = OneAnswerServer("no-store", type = "text/html; charset=utf-8", port = api.port)
        assertEquals(CHAPTER, client.get(api.url).use { it.body.string() })
        portal.close()

        val deletion = OneAnswerServer("no-store", type = "text/html")
        val request = Request.Builder().url(deletion.url).delete().build()
        assertThrows(IOException::class.java) { client.newCall(request).execute() }
        deletion.close()
    }

    /** A gzipped chapter takes half the room of a plain one, so the 5 MiB of the app hold twice as many. */
    @Test
    fun theCacheKeepsTheAnswerAsItArrivedCompressed() {
        val cacheFolder = folder.newFolder()
        val server = OneAnswerServer(KEPT, gzipped = true)
        val client = client(cacheFolder)

        assertEquals(CHAPTER, client.get(server.url).use { it.body.string() })
        server.close()

        val stored = cacheFolder.listFiles { file -> file.name.endsWith(".1") }.orEmpty().single().readBytes()

        assertTrue(stored[0] == GZIP_MAGIC_FIRST && stored[1] == GZIP_MAGIC_SECOND)
        assertEquals(CHAPTER, client.get(server.url).use { it.body.string() })
    }

    private fun OkHttpClient.get(url: String): Response = newCall(Request.Builder().url(url).build()).execute()

    private companion object {
        const val CACHE_BYTES = 1024L * 1024
        const val GZIP_MAGIC_FIRST: Byte = 0x1f
        const val GZIP_MAGIC_SECOND: Byte = 0x8b.toByte()
    }
}

/** Answers the first connection with [CHAPTER] under [cacheControl] and a weak ETag, and closes it. */
private class OneAnswerServer(cacheControl: String, gzipped: Boolean = false, type: String = "application/json",
    port: Int = 0) : Closeable {

    private val socket = ServerSocket(port, 1, InetAddress.getLoopbackAddress())

    val port = socket.localPort
    val url = "http://127.0.0.1:${this.port}/api/chapters/7"

    private val answering: Thread

    init {
        val body = if (gzipped) gzip(CHAPTER) else CHAPTER.toByteArray()
        val lines = listOfNotNull("HTTP/1.1 200 OK", "Cache-Control: $cacheControl", "ETag: W/\"7\"",
            "Content-Encoding: gzip".takeIf { gzipped }, "Content-Type: $type",
            "Content-Length: ${body.size}", "Connection: close")
        val head = lines.joinToString("") { "$it\r\n" } + "\r\n"

        answering = thread(isDaemon = true) {
            runCatching {
                socket.accept().use { connection ->
                    val request = connection.getInputStream().bufferedReader()

                    while (!request.readLine().isNullOrEmpty()) continue

                    connection.getOutputStream().apply { write(head.toByteArray() + body) }.flush()
                }
            }
        }
    }

    /** The port still takes a connection until the thread that waits for one has let it go. */
    override fun close() {
        socket.close()
        answering.join()
    }
}

private fun gzip(text: String): ByteArray = ByteArrayOutputStream().also { bytes ->
    GZIPOutputStream(bytes).use { it.write(text.toByteArray()) }
}.toByteArray()
