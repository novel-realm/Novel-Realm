package com.novelrealm.mobile.core.sitenetwork.webview

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.webkit.WebView
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowWebView

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], application = ScreenshotApplication::class)
class WebViewSupportTest {

    private val context: Context = RuntimeEnvironment.getApplication()

    private fun installWebView(versionName: String?) {
        ShadowWebView.setCurrentWebViewPackage(versionName?.let { PackageInfo().apply { this.versionName = it } })
    }

    @After
    fun removeWebView() = installWebView(null)

    @Test
    fun theVersionIsTheMajorOfTheWebViewPackage() {
        installWebView("120.0.6099.43")

        assertEquals(120, WebViewSupport.majorVersion())
        assertFalse(WebViewSupport.isOutdated())

        installWebView("100.0.4896.127")

        assertTrue(WebViewSupport.isOutdated())
    }

    @Test
    fun aDeviceWithoutAWebViewHasNoVersionAndAnOutdatedOne() {
        installWebView(null)

        assertNull(WebViewSupport.majorVersion())
        assertTrue(WebViewSupport.isOutdated())
    }

    @Test
    fun aWebViewOpensOnlyWhereTheDeviceHasTheFeature() {
        shadowOf(context.packageManager).setSystemFeature(PackageManager.FEATURE_WEBVIEW, true)

        assertTrue(WebViewSupport.isAvailable(context))

        shadowOf(context.packageManager).setSystemFeature(PackageManager.FEATURE_WEBVIEW, false)

        assertFalse(WebViewSupport.isAvailable(context))
    }

    @Test
    fun theDefaultSettingsRunTheScriptsAndKeepTheStorageOfThePages() {
        val webView = WebView(context)

        webView.setDefaultSettings()

        assertTrue(webView.settings.javaScriptEnabled)
        assertTrue(webView.settings.domStorageEnabled)
        assertTrue(webView.settings.useWideViewPort)
    }

    @Test
    fun theHtmlOfAPageComesOutOfTheStringItsScriptReturns() {
        assertEquals("<title>L\u2019\u00c9t\u00e9 \"1\"</title>",
            """"\u003Ctitle>L\u2019Été \"1\"\u003C/title>"""".unquoted())
        assertEquals("", "null".unquoted())
        assertEquals("", "".unquoted())
    }

    @Test
    fun theUserAgentOfAWebViewIsTheOneItIsGiven() {
        val webView = WebView(context)

        webView.setUserAgent("Source agent Chrome/150.0.0.0")

        assertEquals("Source agent Chrome/150.0.0.0", webView.settings.userAgentString)
    }
}
