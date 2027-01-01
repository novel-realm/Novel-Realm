package com.novelrealm.mobile.core.data.sitenetwork

import com.novelrealm.mobile.core.sitenetwork.images.SourceClients
import com.novelrealm.mobile.core.sitenetwork.webview.toWebViewHeaders
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** The headers a WebView opens a page of a site with: those of the source it belongs to. */
class GetWebViewHeaders(private val sources: SourceClients) {

    /**
     * Those of [url] as the source [sourceId] asks for it, its user agent and referer included; without a source,
     * those of the source whose site is there, none for a site no source reads.
     */
    suspend operator fun invoke(url: String, sourceId: Long?): Map<String, String> {
        val source = sourceId?.let { sources.of(it) } ?: url.toHttpUrlOrNull()?.let { sources.at(it.host) }

        return source?.headers?.toWebViewHeaders().orEmpty()
    }
}
