package com.novelrealm.mobile.core.data.sitenetwork

import android.content.Context
import android.webkit.WebStorage
import android.webkit.WebView
import com.novelrealm.mobile.core.sitenetwork.sites.SiteNetwork
import com.novelrealm.mobile.core.sitenetwork.webview.setDefaultSettings
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okhttp3.Headers.Companion.headersOf
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

private const val WEBVIEW_FOLDER = "app_webview"
private const val USER_AGENT_HEADER = "User-Agent"

/**
 * What the device keeps of the member's visits to the sites, and how the app presents itself to them: the cookies
 * the client of the sites shares with every WebView, the data of the WebViews, the user agent and the headers of the
 * sources.
 */
class SiteBrowsingStore(
    private val context: Context,
    private val network: SiteNetwork,
    private val main: CoroutineDispatcher,
    private val io: CoroutineDispatcher,
) {

    fun userAgent(): String = network.userAgent.current()

    fun defaultUserAgent(): String = network.userAgent.default()

    /** Whether [userAgent] can go in a header: OkHttp refuses a request whose header holds a line break, say. */
    fun acceptsUserAgent(userAgent: String): Boolean = runCatching { headersOf(USER_AGENT_HEADER, userAgent) }.isSuccess

    fun webViewHeaders(url: String): Map<String, String> = network.headers.forWebView(url)

    fun clearCookies() = network.cookieJar.removeAll()

    /** Clears the cookies of the site of [url], and tells how many there were. */
    fun clearCookies(url: String): Int = url.toHttpUrlOrNull()?.let { network.cookieJar.remove(it) } ?: 0

    /** Leaves every site: its cookies, where a session is, and what its pages stored on the phone. */
    suspend fun forgetSites() {
        // Android answers a removal of the cookies on the thread that asked, which must have a looper
        withContext(main) { clearCookies() }
        clearWebViewData()
    }

    /**
     * Mihon's « Clear WebView data »: the cache, form data, history and SSL choices of the WebView, the storage of the
     * pages and the WebView's folder. Tells whether it all went; a WebView being updated may refuse.
     */
    suspend fun clearWebViewData(): Boolean {
        val cleared = withContext(main) {
            runCatching {
                WebView(context).run {
                    setDefaultSettings()
                    clearCache(true)
                    clearFormData()
                    clearHistory()
                    clearSslPreferences()
                    destroy()
                }

                WebStorage.getInstance().deleteAllData()
            }.isSuccess
        }

        return cleared && withContext(io) { File(context.applicationInfo.dataDir, WEBVIEW_FOLDER).deleteRecursively() }
    }
}
