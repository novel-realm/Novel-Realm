package com.novelrealm.mobile.core.data.sitenetwork

import com.novelrealm.mobile.core.sitenetwork.images.SourceClient
import com.novelrealm.mobile.core.sitenetwork.images.SourceClients
import kotlinx.coroutines.test.runTest
import okhttp3.Headers.Companion.headersOf
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Test

private const val PAGE = "https://shared.example/novel/1"

class GetWebViewHeadersTest {

    private val first = SourceClient(OkHttpClient(), headersOf("User-Agent", "First agent"))
    private val second = SourceClient(OkHttpClient(), headersOf("User-Agent", "Second agent", "Host", "refused"))

    /** Two sources read the same site, and the first of them keeps its host. */
    private val sources = object : SourceClients {
        override suspend fun of(sourceId: Long): SourceClient? = mapOf(1L to first, 2L to second)[sourceId]

        override fun at(host: String): SourceClient? = first.takeIf { host == "shared.example" }
    }

    private val getHeaders = GetWebViewHeaders(sources)

    @Test
    fun aPageOpensWithTheHeadersOfItsOwnSourceThatAWebViewMaySend() = runTest {
        assertEquals(mapOf("User-Agent" to "Second agent"), getHeaders(PAGE, 2))
        assertEquals(mapOf("User-Agent" to "First agent"), getHeaders(PAGE, 1))
    }

    @Test
    fun aPageWithoutAKnownSourceOpensWithTheHeadersOfTheSiteAtItsAddress() = runTest {
        assertEquals(mapOf("User-Agent" to "First agent"), getHeaders(PAGE, null))
        assertEquals(mapOf("User-Agent" to "First agent"), getHeaders(PAGE, 9))
    }

    @Test
    fun aPageOfNoSourceOpensWithoutHeaders() = runTest {
        assertEquals(emptyMap<String, String>(), getHeaders("https://other.example/", null))
        assertEquals(emptyMap<String, String>(), getHeaders("not an address", null))
    }
}
