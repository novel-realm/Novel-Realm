package com.novelrealm.mobile.core.sitenetwork.images

import com.novelrealm.mobile.core.sitenetwork.webview.toWebViewHeaders
import okhttp3.Call
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request

/**
 * What a source reads its site with: its client, the headers it sends, and the address it reads an image of its site
 * from, which differs when the host of the images of the site moved.
 */
class SourceClient(val client: Call.Factory, val headers: Headers, val imageUrl: (HttpUrl) -> HttpUrl = { it })

/** What each source of the phone reads its site with. */
interface SourceClients {

    /** That of the source [sourceId], once the sources of the phone are read; null when it has no such source. */
    suspend fun of(sourceId: Long): SourceClient?

    /** That of the first source whose site is at [host], for an address that comes without its source. */
    fun at(host: String): SourceClient?
}

/** Says that the image asked for is one of [source], whatever the host it is at, as Mihon's cover names its source. */
fun Request.Builder.imageOf(source: SourceClient?): Request.Builder = tag(SourceClient::class.java, source)

/**
 * The headers a WebView opens the page [url] with, as the source [sourceId] asks for it, its user agent and referer
 * included; without a source, those of the source whose site is there, none for a site no source reads.
 */
suspend fun SourceClients.webViewHeaders(url: String, sourceId: Long?): Map<String, String> {
    val source = sourceId?.let { of(it) } ?: url.toHttpUrlOrNull()?.let { at(it.host) }

    return source?.headers?.toWebViewHeaders().orEmpty()
}
