package com.novelrealm.mobile.core.data.source.http

import com.novelrealm.mobile.core.data.source.SiteAnswer
import com.novelrealm.mobile.core.data.source.SiteStub
import com.novelrealm.mobile.core.data.source.catalogue.PageChangedException
import com.novelrealm.mobile.core.sitenetwork.sites.CloudflareChallengeException
import com.novelrealm.mobile.core.sitenetwork.sites.SiteException
import java.io.IOException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.Headers.Companion.headersOf
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val PAGE = "https://novels.example/novel/1"

private fun failingWith(failure: IOException) = OkHttpClient.Builder()
    .addInterceptor(Interceptor { throw failure })
    .build()

private suspend fun OkHttpClient.failure(): Throwable? =
    runCatching { call(Request.Builder().url(PAGE).build()).close() }.exceptionOrNull()

class HttpCallsTest {

    @Test
    fun aFailureAScreenActsOnReachesTheSourceWithItsType() = runTest {
        val challenge = CloudflareChallengeException(PAGE)

        val failure = failingWith(challenge).failure()

        assertTrue(failure is CloudflareChallengeException)
        assertEquals(PAGE, (failure as? SiteException)?.url)
        assertEquals(1, failure?.suppressed?.size)
    }

    @Test
    fun anyOtherFailureIsAnIOExceptionAroundIt() = runTest {
        val dropped = IOException("connection reset")

        val failure = failingWith(dropped).failure()

        assertTrue(failure is IOException && failure !is SiteException)
        assertTrue(generateSequence(failure) { it.cause }.any { it === dropped })
    }

    @Test
    fun anAnswerOutside2xxIsASiteExceptionNamingTheSite() = runTest {
        val site = SiteStub { SiteAnswer("", code = 503) }

        val failure = site.client.failure() as? HttpException

        assertEquals(503, failure?.code)
        assertEquals("novels.example", failure?.host)
        assertFalse(failure?.url.isNullOrEmpty())
    }

    @Test
    fun onlyAChallengeOfCloudflareSendsTheMemberToTheWebView() = runTest {
        val server = mapOf("Server" to "cloudflare")
        val challenge = SiteStub { SiteAnswer("Just a moment...", 403, server + ("cf-mitigated" to "challenge")) }
        val blocked = SiteStub { SiteAnswer("Sorry, you have been blocked", 403, server) }
        val down = SiteStub { SiteAnswer("Web server is down", 503, server) }

        val failures = listOf(blocked, down).map { (it.client.failure() as? HttpException)?.code }

        assertTrue(challenge.client.failure() is CloudflareChallengeException)
        assertEquals(listOf(403, 503), failures)
    }

    @Test
    fun aPageInPlaceOfTheJsonOfTheSiteIsAPageThatChanged() = runTest {
        val portal = SiteStub { SiteAnswer("<html>Sign in to the Wi-Fi</html>") }

        val failure = runCatching {
            portal.client.get(PAGE, headersOf()).parseAs<List<String>>(Json)
        }.exceptionOrNull() as? PageChangedException

        assertEquals(PAGE, failure?.url)
    }
}
