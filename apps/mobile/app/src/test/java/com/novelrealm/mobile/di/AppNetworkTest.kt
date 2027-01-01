package com.novelrealm.mobile.di

import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.data.session.TokenStore
import com.novelrealm.mobile.core.network.AuthInterceptor
import com.novelrealm.mobile.core.network.CacheFallbackInterceptor
import com.novelrealm.mobile.core.network.UncaughtExceptionInterceptor
import com.novelrealm.mobile.core.sitenetwork.sites.HttpsOnlyInterceptor
import com.novelrealm.mobile.testing.InMemorySharedPreferences
import com.novelrealm.mobile.testing.InMemoryTokenVault
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import okhttp3.logging.HttpLoggingInterceptor.Level
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AppNetworkTest {
    @get:Rule
    val cacheFolder = TemporaryFolder()

    private fun network(bodyLogRequested: Boolean = false): AppNetwork {
        val tokens = TokenStore(InMemoryTokenVault()) { InMemorySharedPreferences() }

        return AppNetwork(tokens, SessionStore(tokens), cacheFolder.root) { bodyLogRequested }
    }

    private val AppNetwork.apiClient get() = retrofit.callFactory() as OkHttpClient

    @Test
    fun theApiTheLiveStreamsAndTheDownloadsShareOneConnectionPoolAndOneDispatcher() {
        val network = network()

        listOf(network.downloadClient, network.liveClient).forEach { client ->
            assertSame(network.apiClient.connectionPool, client.connectionPool)
            assertSame(network.apiClient.dispatcher, client.dispatcher)
        }
    }

    @Test
    fun noClientOfTheApiNorOfTheDownloadsSpeaksPlainHttp() {
        val network = network()
        val cards = network.cards { true }.callFactory() as OkHttpClient

        listOf(network.apiClient, network.downloadClient, network.liveClient, cards).forEach { client ->
            assertEquals(1, client.networkInterceptors.count { it is HttpsOnlyInterceptor })
        }

        assertEquals(setOf("192.168.1.20"), plainApiHosts(debug = true, "http://192.168.1.20:8080/"))
        assertEquals(emptySet<String>(), plainApiHosts(debug = false, "http://192.168.1.20:8080/"))
    }

    @Test
    fun onlyTheApiKeepsItsAnswersInTheCacheOfTheApp() {
        val network = network()

        assertEquals(File(cacheFolder.root, "network_cache"), network.apiClient.cache?.directory)
        assertNull(network.liveClient.cache)
        assertNull(network.downloadClient.cache)
    }

    @Test
    fun theApiClientCatchesEveryFailureFirstAndFallsBackOnItsCacheBelowTheToken() {
        val interceptors = network().apiClient.interceptors

        assertTrue(interceptors.first() is UncaughtExceptionInterceptor)
        assertTrue(interceptors.indexOfFirst { it is CacheFallbackInterceptor } >
            interceptors.indexOfFirst { it is AuthInterceptor })
    }

    @Test
    fun theLiveStreamsHaveNoCacheToFallBackOn() {
        val interceptors = network().liveClient.interceptors

        assertTrue(interceptors.first() is UncaughtExceptionInterceptor)
        assertFalse(interceptors.any { it is CacheFallbackInterceptor })
    }

    @Test
    fun theDownloadClientCarriesNeitherTheSessionTokenNorTheLogging() {
        val interceptors = network().downloadClient.interceptors

        assertTrue(interceptors.none { it is AuthInterceptor || it is HttpLoggingInterceptor })
    }

    @Test
    fun aDebugBuildLogsTheBodiesOnlyWhenTheyAreRequested() {
        fun loggedLevel(requested: Boolean) =
            network(requested).apiClient.interceptors.filterIsInstance<HttpLoggingInterceptor>().single().level

        assertEquals(Level.BASIC, loggedLevel(requested = false))
        assertEquals(Level.BODY, loggedLevel(requested = true))
    }

    @Test
    fun aReleaseBuildLogsNothingEvenWhenTheBodiesAreRequested() {
        assertEquals(Level.NONE, httpLoggingLevel(debug = false, bodyRequested = true))
        assertEquals(Level.NONE, httpLoggingLevel(debug = false, bodyRequested = false))
    }
}
