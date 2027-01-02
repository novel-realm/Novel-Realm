package com.novelrealm.mobile.core.data.extension.manager

import com.novelrealm.mobile.core.data.source.http.awaitSuccess
import java.io.IOException
import java.net.HttpURLConnection.HTTP_PARTIAL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.CacheControl
import okhttp3.Call
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/** The lists of the repositories and the code of their extensions, asked anew each time by a [client] kept to https. */
class ExtensionDownloads(private val client: OkHttpClient, private val ioDispatcher: CoroutineDispatcher) {

    /** @throws IOException when the address does not answer with a file */
    suspend fun text(link: HttpUrl): String = coroutineScope {
        val call = client.newCall(Request.Builder().url(link).cacheControl(CacheControl.FORCE_NETWORK).build())
        val text = async(ioDispatcher) { fileOf(call) }

        try {
            text.await()
        } catch (stop: CancellationException) {
            // The thread that reads the file hears nothing of a cancellation until the call is over.
            call.cancel()

            throw stop
        }
    }

    private suspend fun fileOf(call: Call): String = try {
        call.awaitSuccess().use { response ->
            if (response.code == HTTP_PARTIAL) throw IOException("Incomplete file at ${call.request().url}")

            response.body.string()
        }
    } catch (error: IOException) {
        // A download given up loses its connection too, which is no failure.
        currentCoroutineContext().ensureActive()

        throw error
    }

    /** @throws IOException when [link] is no web address, or does not answer with a file */
    suspend fun text(link: String): String = text(link.toHttpUrlOrNull() ?: throw IOException("No address: $link"))
}
