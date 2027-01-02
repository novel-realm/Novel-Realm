package com.novelrealm.mobile.core.data.sitenetwork

import android.content.Context
import com.novelrealm.mobile.core.sitenetwork.sites.SiteNetwork
import com.novelrealm.mobile.core.sitenetwork.sites.SiteNetworkConfig
import com.novelrealm.mobile.core.sitenetwork.sites.SiteUserAgent
import com.novelrealm.mobile.testing.ScreenshotApplication
import java.io.File
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.Cookie
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private val Site = "https://novels.example/novel/1".toHttpUrl()
private val Other = "https://other.example/".toHttpUrl()

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], application = ScreenshotApplication::class)
class SiteBrowsingStoreTest {

    private val context: Context = RuntimeEnvironment.getApplication()

    private var chosen: String? = null

    private val network = SiteNetwork(SiteNetworkConfig(context, File(context.cacheDir, "sites"), null,
        SiteUserAgent({ 150 }) { chosen })).also { it.cookieJar.removeAll() }

    private val dispatcher = UnconfinedTestDispatcher()

    private val store = SiteBrowsingStore(context, network, dispatcher, dispatcher)

    private fun liveCookies(url: HttpUrl) = network.cookieJar.get(url).filter { it.value.isNotBlank() }

    @Test
    fun theSitesSeeTheMembersUserAgentOverTheDefault() {
        assertEquals(store.defaultUserAgent(), store.userAgent())

        chosen = "Member agent"

        assertEquals("Member agent", store.userAgent())
    }

    @Test
    fun clearingTheCookiesOfASiteLeavesTheOthers() {
        network.cookieJar.saveFromResponse(Site, listOfNotNull(Cookie.parse(Site, "session=abc")))
        network.cookieJar.saveFromResponse(Other, listOfNotNull(Cookie.parse(Other, "theme=dark")))

        assertEquals(1, store.clearCookies(Site.toString()))
        assertEquals(0, store.clearCookies("not an address"))
        assertTrue(liveCookies(Site).isEmpty())
        assertEquals(1, liveCookies(Other).size)

        store.clearCookies()

        assertTrue(liveCookies(Other).isEmpty())
    }

    @Test
    fun clearingTheWebViewDataRemovesItsFolder() = runTest(dispatcher) {
        val folder = File(context.applicationInfo.dataDir, "app_webview").also { File(it, "Default").mkdirs() }

        assertTrue(store.clearWebViewData())
        assertFalse(folder.exists())
    }
}
