package com.novelrealm.mobile.core.sitenetwork.images

import okhttp3.Call
import okhttp3.Headers.Companion.headersOf
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val API_HOST = "api.novelrealm.test"

/** A client that keeps the requests it is asked for; the tests never run its calls. */
private class Recorder : Call.Factory {
    val requests = mutableListOf<Request>()
    private val client = OkHttpClient()

    override fun newCall(request: Request): Call = client.newCall(request.also { requests += it })
}

/** The one [source] of a phone, whose site is at [host]. */
private class SourceAt(private val host: String, private val source: SourceClient) : SourceClients {
    override suspend fun of(sourceId: Long): SourceClient? = null

    override fun at(host: String): SourceClient? = source.takeIf { host == this.host }
}

class ImageCallsTest {

    private val api = Recorder()
    private val sites = Recorder()
    private val source = Recorder()
    private val sourceHeaders = headersOf("Referer", "https://novels.example/", "User-Agent", "Chrome/150")

    private val calls = ImageCalls(API_HOST, api, sites,
        SourceAt("novels.example", SourceClient(source, sourceHeaders)))

    private fun image(url: String, vararg headers: Pair<String, String>) =
        Request.Builder().url(url).apply { headers.forEach { (name, value) -> header(name, value) } }.build()

    @Test
    fun anImageOfTheApiSharesTheConnectionsOfTheApiAsItWasAsked() {
        val asked = image("https://$API_HOST/uploads/cover.webp")

        calls.newCall(asked)

        assertEquals(listOf(asked), api.requests)
        assertTrue(sites.requests.isEmpty() && source.requests.isEmpty())
    }

    @Test
    fun aCoverAtTheHostOfASiteGoesThroughItsSourceWithItsHeaders() {
        calls.newCall(image("https://novels.example/wp-content/uploads/cover.jpg"))

        val sent = source.requests.single()

        assertEquals("https://novels.example/", sent.header("Referer"))
        assertEquals("Chrome/150", sent.header("User-Agent"))
        assertTrue(sent.cacheControl.noStore)
    }

    @Test
    fun anImageGoesThroughTheSourceItIsOfWhateverTheHostItIsAt() {
        val own = Recorder()
        val ownSource = SourceClient(own, headersOf("Referer", "https://other.example/"))
        val addresses = listOf("https://i0.cdn.example/cover.jpg", "https://novels.example/shared/cover.jpg")

        addresses.forEach { calls.newCall(image(it).newBuilder().imageOf(ownSource).build()) }

        assertEquals(addresses, own.requests.map { it.url.toString() })
        assertEquals(listOf("https://other.example/", "https://other.example/"),
            own.requests.map { it.header("Referer") })
        assertTrue(source.requests.isEmpty() && sites.requests.isEmpty())
    }

    @Test
    fun anImageKeptAtAHostItsSiteLeftIsAskedAtTheHostThatTookItOver() {
        val moved = SourceClient(source, sourceHeaders) { it.newBuilder().host("images.live.example").build() }
        val moving = ImageCalls(API_HOST, api, sites, SourceAt("images.novels.example", moved))

        moving.newCall(image("https://images.novels.example/novel/a.jpg"))

        assertEquals("https://images.live.example/novel/a.jpg", source.requests.single().url.toString())
        assertEquals("https://novels.example/", source.requests.single().header("Referer"))
    }

    @Test
    fun theHeadersTheScreenGaveWinOverThoseOfTheSource() {
        calls.newCall(image("https://novels.example/cover.jpg", "Referer" to "https://novels.example/novel/a/"))

        assertEquals("https://novels.example/novel/a/", source.requests.single().header("Referer"))
    }

    @Test
    fun anImageNoSourceClaimsGoesThroughTheClientOfTheSitesWithoutItsCache() {
        calls.newCall(image("https://media.gifs.example/still.gif"))

        val sent = sites.requests.single()

        assertTrue(sent.cacheControl.noStore)
        assertNull(sent.header("Referer"))
        assertTrue(api.requests.isEmpty() && source.requests.isEmpty())
    }
}
