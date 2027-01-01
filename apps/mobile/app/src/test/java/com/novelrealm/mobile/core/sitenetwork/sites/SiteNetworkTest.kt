package com.novelrealm.mobile.core.sitenetwork.sites

import android.content.Context
import com.novelrealm.mobile.core.data.source.LoopbackSite
import com.novelrealm.mobile.core.network.AuthInterceptor
import com.novelrealm.mobile.core.network.CacheFallbackInterceptor
import com.novelrealm.mobile.core.network.LanguageInterceptor
import com.novelrealm.mobile.core.network.UncaughtExceptionInterceptor
import com.novelrealm.mobile.core.sitenetwork.cloudflare.CloudflareInterceptor
import com.novelrealm.mobile.core.sitenetwork.dns.DohProvider
import com.novelrealm.mobile.core.sitenetwork.ratelimit.RateLimitInterceptor
import com.novelrealm.mobile.testing.ScreenshotApplication
import java.io.File
import java.net.ProtocolException
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.brotli.BrotliInterceptor
import okhttp3.dnsoverhttps.DnsOverHttps
import okhttp3.logging.HttpLoggingInterceptor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], application = ScreenshotApplication::class)
class SiteNetworkTest {

    private val context: Context = RuntimeEnvironment.getApplication()

    private val cache = File(context.cacheDir, "site_network_cache")

    private fun network(doh: DohProvider? = null, log: ((String) -> Unit)? = null) =
        SiteNetwork(SiteNetworkConfig(context, cache, doh, SiteUserAgent({ 150 }), log))

    @Test
    fun theSitesClientCarriesNothingOfTheNovelRealmApi() {
        val client = network().client
        val apiPieces = listOf(AuthInterceptor::class, LanguageInterceptor::class, CacheFallbackInterceptor::class)
        val pieces = (client.interceptors + client.networkInterceptors).map { it::class }

        assertTrue(pieces.none { it in apiPieces })
    }

    @Test
    fun theClientRunsMihonsInterceptorsInMihonsOrder() {
        val classes = network().client.interceptors.map { it::class }

        assertEquals(listOf(UncaughtExceptionInterceptor::class, UserAgentInterceptor::class,
            BrotliInterceptor::class, CloudflareInterceptor::class, RateLimitInterceptor::class), classes)
    }

    @Test
    fun anExtensionReadsItsSiteAsTheSourcesDoButMeetsItsChecksItself() {
        val network = network(DohProvider.CLOUDFLARE, log = {})
        val (client, extensions) = network.client to network.extensionClient
        val withoutSolver = client.interceptors.map { it::class } - CloudflareInterceptor::class

        assertEquals(withoutSolver, extensions.interceptors.map { it::class })
        assertSame(client.cookieJar, extensions.cookieJar)
        assertSame(client.cache, extensions.cache)
        assertSame(client.dns, extensions.dns)
        assertSame(client.connectionPool, extensions.connectionPool)
        assertEquals(client.callTimeoutMillis, extensions.callTimeoutMillis)
    }

    @Test
    fun onlyTheExtensionsReadASiteInPlainHttp() {
        LoopbackSite().use { site ->
            val network = network()
            val page = Request.Builder().url(site.address("plain.example")).build()

            fun read(client: OkHttpClient) = client.newBuilder().dns(site.client.dns).build().newCall(page).execute()

            assertEquals(200, read(network.extensionClient).use { it.code })
            assertThrows(ProtocolException::class.java) { read(network.client) }
        }
    }

    @Test
    fun aHostThatAskedTheSourcesForAPauseIsLeftAloneByTheExtensionsToo() {
        val network = network()
        val page = Request.Builder().url("https://novels.example/").build()

        network.rateLimits.window("novels.example").backOff(retryAfterMillis = 60_000)

        assertThrows(SiteRateLimitedException::class.java) { network.extensionClient.newCall(page).execute() }
    }

    @Test
    fun theClientLogsTheHeadersOfTheSitesOnlyWithTheVerboseLoggingAndNeverTheirCookies() {
        fun logging(log: ((String) -> Unit)?) =
            network(log = log).client.networkInterceptors.filterIsInstance<HttpLoggingInterceptor>()

        val logging = logging {}.single()

        assertTrue(logging(null).isEmpty())
        assertEquals(HttpLoggingInterceptor.Level.HEADERS, logging.level)
        assertTrue(headersRedacted(logging, "Cookie", "Set-Cookie", "Authorization"))
    }

    @Test
    fun theClientSharesItsCookiesWithTheWebViewsAndCachesInItsOwnFolder() {
        val network = network()
        val client = network.client

        assertSame(network.cookieJar, client.cookieJar)
        assertEquals(cache, client.cache?.directory)
    }

    @Test
    fun theClientWaitsAsMihonsDoes() {
        val client = network().client

        assertEquals(30_000, client.connectTimeoutMillis)
        assertEquals(30_000, client.readTimeoutMillis)
        assertEquals(120_000, client.callTimeoutMillis)
    }

    @Test
    fun theClientResolvesThroughTheChosenProviderOnly() {
        assertSame(Dns.SYSTEM, network().client.dns)
        assertEquals("https://cloudflare-dns.com/dns-query",
            (network(DohProvider.CLOUDFLARE).client.dns as? DnsOverHttps)?.url.toString())
    }
}

/** Whether [logging] hides the values of the headers [names]: OkHttp keeps its list of them private. */
private fun headersRedacted(logging: HttpLoggingInterceptor, vararg names: String): Boolean {
    val field = HttpLoggingInterceptor::class.java.getDeclaredField("headersToRedact").apply { isAccessible = true }
    val redacted = (field.get(logging) as Set<*>).map { it.toString().lowercase() }

    return names.all { it.lowercase() in redacted }
}
