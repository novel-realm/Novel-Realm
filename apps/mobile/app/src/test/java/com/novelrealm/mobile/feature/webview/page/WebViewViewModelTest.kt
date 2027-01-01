package com.novelrealm.mobile.feature.webview.page

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import com.novelrealm.mobile.core.data.sitenetwork.GetWebViewHeaders
import com.novelrealm.mobile.core.data.sitenetwork.SiteBrowsingStore
import com.novelrealm.mobile.core.sitenetwork.images.SourceClient
import com.novelrealm.mobile.core.sitenetwork.images.SourceClients
import com.novelrealm.mobile.core.sitenetwork.sites.SiteNetwork
import com.novelrealm.mobile.core.sitenetwork.sites.SiteNetworkConfig
import com.novelrealm.mobile.core.sitenetwork.sites.SiteUserAgent
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.ScreenshotApplication
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import okhttp3.Cookie
import okhttp3.Headers.Companion.headersOf
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private const val PAGE = "https://novels.example/novel/1"
private const val SOURCE_ID = 7L

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], application = ScreenshotApplication::class)
class WebViewViewModelTest {

    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val context: Context = RuntimeEnvironment.getApplication()

    private val network = SiteNetwork(SiteNetworkConfig(context, File(context.cacheDir, "sites"), null,
        SiteUserAgent({ 150 }))).also { it.cookieJar.removeAll() }

    private val opened = CompletableDeferred<Unit>()

    /** The source [SOURCE_ID] of the page, once the sources of the phone are read. */
    private val sources = object : SourceClients {
        override suspend fun of(sourceId: Long): SourceClient? {
            opened.await()

            return SourceClient(OkHttpClient(), headersOf("Referer", "https://novels.example/"))
                .takeIf { sourceId == SOURCE_ID }
        }

        override fun at(host: String): SourceClient? = null
    }

    private fun viewModel(title: String? = "Novel") = WebViewViewModel(
        SavedStateHandle(mapOf("url" to PAGE, "title" to title, "sourceId" to SOURCE_ID)), GetWebViewHeaders(sources),
        SiteBrowsingStore(context, network, mainDispatcher.dispatcher, mainDispatcher.dispatcher),
    )

    @Test
    fun thePageOpensWithTheHeadersOfItsSourceOnceTheyAreKnownAndTheUserAgentOfTheSites() {
        val viewModel = viewModel()
        val waiting = viewModel.uiState.value

        opened.complete(Unit)

        val state = viewModel.uiState.value

        assertNull(waiting.headers)
        assertEquals(WebViewRoute(PAGE, "Novel", SOURCE_ID), state.route)
        assertEquals(PAGE, state.url)
        assertEquals("Novel", state.title)
        assertEquals(mapOf("Referer" to "https://novels.example/"), state.headers)
        assertEquals(network.userAgent.default(), state.userAgent)
    }

    @Test
    fun theBarFollowsThePageAndKeepsItsTitleUntilThePageNamesItself() {
        val viewModel = viewModel()

        viewModel.onAction(WebViewAction.PageChanged("https://novels.example/novel/2", null))

        assertEquals("https://novels.example/novel/2", viewModel.uiState.value.url)
        assertEquals("Novel", viewModel.uiState.value.title)

        viewModel.onAction(WebViewAction.PageChanged("https://novels.example/novel/3", "Chapter 3"))

        assertEquals("Chapter 3", viewModel.uiState.value.title)
    }

    @Test
    fun aCloudflareCheckRaisesTheHelpUntilThePageMovesOn() {
        val viewModel = viewModel()

        viewModel.onAction(WebViewAction.PageChecked(true))

        assertTrue(viewModel.uiState.value.challenge)

        viewModel.onAction(WebViewAction.PageChecked(false))

        assertFalse(viewModel.uiState.value.challenge)
    }

    @Test
    fun clearingTheCookiesClearsThoseOfTheSiteShown() {
        val viewModel = viewModel(title = null)
        val url = PAGE.toHttpUrl()

        network.cookieJar.saveFromResponse(url, listOfNotNull(Cookie.parse(url, "cf_clearance=xyz")))
        assertEquals(listOf("xyz"), network.cookieJar.get(url).map { it.value })
        viewModel.onAction(WebViewAction.ClearCookies)

        val state = viewModel.uiState.value

        assertTrue(network.cookieJar.get(url).all { it.value.isBlank() })
        assertEquals(PAGE, state.url)
    }
}
