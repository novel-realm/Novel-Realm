package com.novelrealm.mobile.core.sitenetwork.sites

import com.novelrealm.mobile.core.data.source.LoopbackSite
import java.net.ProtocolException
import java.util.concurrent.CopyOnWriteArrayList
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

private const val OK = 200
private const val FOUND = 302

class HttpsOnlyInterceptorTest {

    private val received = CopyOnWriteArrayList<String>()

    /** Answers every request, but sends `/moved` to a host in plain http. */
    private val site = LoopbackSite { exchange ->
        received += "${exchange.requestHeaders.getFirst("Host").substringBefore(':')}${exchange.requestURI}"

        if (exchange.requestURI.path == "/moved") {
            exchange.responseHeaders.add("Location", "http://plain.example:${exchange.localAddress.port}/")
            exchange.sendResponseHeaders(FOUND, -1)
        } else {
            exchange.sendResponseHeaders(OK, -1)
        }
    }

    private val client = site.client.newBuilder()
        .addNetworkInterceptor(HttpsOnlyInterceptor(setOf("lan.example"))).build()

    private fun get(host: String, path: String = "/"): Int =
        client.newCall(Request.Builder().url(site.address(host) + path).build()).execute().use { it.code }

    @After
    fun close() = site.close()

    @Test
    fun aRequestInClearReachesNoOtherHostThanThoseOfADevelopmentApi() {
        assertThrows(ProtocolException::class.java) { get("plain.example") }

        assertEquals(emptyList<String>(), received)

        listOf("localhost", "127.0.0.1", "lan.example").forEach { assertEquals(OK, get(it)) }
    }

    @Test
    fun aRedirectionToAnAddressInClearIsRefusedToo() {
        assertThrows(ProtocolException::class.java) { get("localhost", "/moved") }

        assertEquals(listOf("localhost/moved"), received)
    }
}
