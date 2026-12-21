package com.novelrealm.mobile.core.data.live

import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.Closeable
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

private const val CHAPTER_ID = 7L
private const val CRLF = "\r\n"
private val OK_HEAD = httpHead("HTTP/1.1 200 OK", "Content-Type: text/event-stream")
private val EVENT = eventStream(":ping", "", "event: discussion", """data: {"kind":"CHAPTER_COMMENT"}""", "")
private const val WAIT_SECONDS = 5L

/** Through a real socket on a local port, so that the server sees the client close the stream. */
class OkHttpChapterLiveApiTest {

    private val ioDispatcher: ExecutorCoroutineDispatcher = Executors.newSingleThreadExecutor().asCoroutineDispatcher()

    @After
    fun closeDispatcher() = ioDispatcher.close()

    @Test
    fun theStreamOfTheChapterIsAskedForAndRelayedUntilTheServerEndsIt() = runTest {
        StreamServer(OK_HEAD + EVENT, keepOpen = false).use { server ->
            val signals = api(server.url).connect(CHAPTER_ID).toList()

            assertEquals("GET /api/chapters/7/live HTTP/1.1", server.requestLine)
            assertTrue(server.acceptsEventStream)
            assertEquals(
                listOf(
                    LiveSignal.Opened,
                    LiveSignal.Received(ServerSentEvent("discussion", """{"kind":"CHAPTER_COMMENT"}""")),
                ),
                signals,
            )
        }
    }

    @Test
    fun theQueryOfAStreamIsAddedToItsPath() = runTest {
        StreamServer(OK_HEAD + EVENT, keepOpen = false).use { server ->
            api(server.url).connectTo("api/messaging/stream", mapOf("device" to "a1-b2")).toList()

            assertEquals("GET /api/messaging/stream?device=a1-b2 HTTP/1.1", server.requestLine)
        }
    }

    @Test
    fun theConnectionClosesOnceTheStreamIsCollectedNoMore() = runTest {
        StreamServer(OK_HEAD + EVENT, keepOpen = true).use { server ->
            val signals = api(server.url).connect(CHAPTER_ID).take(2).toList()

            assertEquals(2, signals.size)
            assertTrue(server.awaitClientGone())
        }
    }

    @Test
    fun aClientErrorRefusesTheStreamAndAServerErrorOnlyInterruptsIt() = runTest {
        StreamServer(httpHead("HTTP/1.1 404 Not Found", "Content-Length: 0"), keepOpen = false).use { server ->
            val refusal = runCatching { api(server.url).connect(CHAPTER_ID).toList() }.exceptionOrNull()

            assertEquals(404, (refusal as? LiveStreamRefusedException)?.status)
        }

        val unavailable = httpHead("HTTP/1.1 503 Service Unavailable", "Content-Length: 0")

        StreamServer(unavailable, keepOpen = false).use { server ->
            val failure = runCatching { api(server.url).connect(CHAPTER_ID).toList() }.exceptionOrNull()

            assertTrue(failure is IOException)
        }
    }

    private fun api(baseUrl: HttpUrl) = OkHttpChapterLiveApi(OkHttpClient(), baseUrl, ioDispatcher)
}

/** The status line and headers of an HTTP answer, ended by the blank line before its body. */
private fun httpHead(vararg lines: String): String = lines.joinToString(separator = CRLF, postfix = CRLF + CRLF)

/**
 * A server of one connection on a local port: it reads the request, writes [response], then closes the connection, or
 * with [keepOpen] keeps it open as a stream does until the client goes.
 */
private class StreamServer(private val response: String, private val keepOpen: Boolean) : Closeable {

    private val socket = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
    private val clientGone = CountDownLatch(1)

    val url: HttpUrl = "http://127.0.0.1:${socket.localPort}/".toHttpUrl()

    @Volatile
    var requestLine: String = ""
        private set

    @Volatile
    var acceptsEventStream: Boolean = false
        private set

    init {
        thread(isDaemon = true) { serve() }
    }

    fun awaitClientGone(): Boolean = clientGone.await(WAIT_SECONDS, TimeUnit.SECONDS)

    override fun close() = socket.close()

    private fun serve() {
        socket.accept().use { connection ->
            val head = connection.getInputStream().bufferedReader()
            val lines = generateSequence { head.readLine() }.takeWhile { it.isNotEmpty() }.toList()

            requestLine = lines.first()
            acceptsEventStream = lines.any { it.equals("Accept: text/event-stream", ignoreCase = true) }
            connection.getOutputStream().apply { write(response.toByteArray()) }.flush()

            // The client going shows as the end of its input, or as a reset of the connection.
            val gone = keepOpen && runCatching { head.read() < 0 }.getOrDefault(true)

            if (gone) clientGone.countDown()
        }
    }
}
