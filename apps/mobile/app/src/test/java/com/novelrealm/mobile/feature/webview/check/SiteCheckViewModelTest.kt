package com.novelrealm.mobile.feature.webview.check

import com.novelrealm.mobile.core.data.sitenetwork.SiteBrowsingStore
import com.novelrealm.mobile.core.sitenetwork.checks.MemberCheckStore
import com.novelrealm.mobile.core.sitenetwork.checks.SiteCheck
import com.novelrealm.mobile.core.sitenetwork.sites.SiteNetwork
import com.novelrealm.mobile.core.sitenetwork.sites.SiteNetworkConfig
import com.novelrealm.mobile.core.sitenetwork.sites.SiteUserAgent
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.ScreenshotApplication
import java.io.File
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import okhttp3.HttpUrl.Companion.toHttpUrl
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], application = ScreenshotApplication::class)
class SiteCheckViewModelTest {

    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val context = RuntimeEnvironment.getApplication()

    private val network = SiteNetwork(SiteNetworkConfig(context, File(context.cacheDir, "sites"), null,
        SiteUserAgent({ 150 }))).also { it.cookieJar.removeAll() }

    private val memberCheck = MemberCheckStore(network.cookieJar, { 0 }, mainDispatcher.dispatcher) { true }

    private val viewModel by lazy {
        SiteCheckViewModel(memberCheck, SiteBrowsingStore(context, network, mainDispatcher.dispatcher,
            mainDispatcher.dispatcher))
    }

    private fun TestScope.ask(userAgent: String?) =
        async(mainDispatcher.dispatcher) { memberCheck.pass(SiteCheck(PAGE.toHttpUrl(), userAgent)) }

    @Test
    fun thePageOpensAsTheRequestAskedForItAndClosesOnceTheSiteShowsItsOwn() = runTest(mainDispatcher.dispatcher) {
        val answer = ask("Source agent")
        val page = viewModel.uiState.value.page

        assertEquals(PAGE to "Source agent", page?.url to page?.userAgent)
        assertEquals(emptyMap<String, String>(), page?.headers)

        viewModel.onAction(SiteCheckAction.PageRead(PAGE, "<title>Just a moment...</title>"))

        assertEquals(page, viewModel.uiState.value.page)

        viewModel.onAction(SiteCheckAction.PageRead(PAGE, "<title>A river</title>"))

        assertTrue(answer.await())
        assertNull(viewModel.uiState.value.page)
    }

    @Test
    fun leavingThePageGivesTheCheckUp() = runTest(mainDispatcher.dispatcher) {
        val answer = ask(userAgent = null)

        assertEquals(network.userAgent.current(), viewModel.uiState.value.page?.userAgent)

        viewModel.onAction(SiteCheckAction.Leave)

        assertFalse(answer.await())
        assertNull(viewModel.uiState.value.page)
    }
}
