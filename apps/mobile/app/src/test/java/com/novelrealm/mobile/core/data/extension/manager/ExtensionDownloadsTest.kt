package com.novelrealm.mobile.core.data.extension.manager

import com.novelrealm.mobile.core.data.source.LoopbackSite
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Call
import okhttp3.EventListener
import org.junit.After
import org.junit.Test

private const val OK = 200
private const val SIZE = 1_000L

class ExtensionDownloadsTest {

    private val over = CountDownLatch(1)
    private val reading = CompletableDeferred<Unit>()
    private val ioDispatcher = Executors.newSingleThreadExecutor().asCoroutineDispatcher()

    /** Sends the first letters of a file, then keeps the phone waiting for the rest. */
    private val site = LoopbackSite { exchange ->
        exchange.sendResponseHeaders(OK, SIZE)
        exchange.responseBody.write("code".toByteArray())
        exchange.responseBody.flush()
        over.await()
    }

    private val client = site.client.newBuilder().eventListener(object : EventListener() {
        override fun responseBodyStart(call: Call) {
            reading.complete(Unit)
        }
    }).build()

    @After
    fun close() {
        over.countDown()
        site.close()
        ioDispatcher.close()
    }

    @Test
    fun aDownloadGivenUpStopsInTheMiddleOfTheFile() = runBlocking {
        val download = launch {
            ExtensionDownloads(client, ioDispatcher).text("${site.address("localhost")}/alpha")
        }

        reading.await()

        withTimeout(5.seconds) { download.cancelAndJoin() }
    }
}
