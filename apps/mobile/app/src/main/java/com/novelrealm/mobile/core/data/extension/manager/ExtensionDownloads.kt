package com.novelrealm.mobile.core.data.extension.manager

import com.novelrealm.mobile.core.data.source.http.call
import java.io.IOException
import java.net.HttpURLConnection.HTTP_PARTIAL
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/** The lists of the repositories and the code of their extensions, asked anew each time by a [client] kept to https. */
class ExtensionDownloads(private val client: OkHttpClient, private val ioDispatcher: CoroutineDispatcher) {

    /** @throws IOException when the address does not answer with a file */
    suspend fun text(link: HttpUrl): String = withContext(ioDispatcher) {
        client.call(Request.Builder().url(link).cacheControl(CacheControl.FORCE_NETWORK).build())
            .use { response ->
                if (response.code == HTTP_PARTIAL) throw IOException("Incomplete file at $link")

                response.body.string()
            }
    }

    /** @throws IOException when [link] is no web address, or does not answer with a file */
    suspend fun text(link: String): String = text(link.toHttpUrlOrNull() ?: throw IOException("No address: $link"))
}
