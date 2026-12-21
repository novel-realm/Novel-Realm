package com.novelrealm.mobile.core.data.live

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.net.HttpURLConnection.HTTP_CLIENT_TIMEOUT

private const val ACCEPT_HEADER = "Accept"
private const val EVENT_STREAM = "text/event-stream"
private const val TOO_MANY_REQUESTS = 429
private const val FIRST_SERVER_ERROR = 500

/**
 * [ChapterLiveApi] over OkHttp. [client] carries the session token like the client of the generated APIs, but must
 * read for longer than the 25 s between two heartbeats of the server, and log no body: logging one buffers it whole,
 * and a stream never ends.
 */
class OkHttpChapterLiveApi(
    private val client: OkHttpClient,
    private val baseUrl: HttpUrl,
    private val ioDispatcher: CoroutineDispatcher,
) : ChapterLiveApi {

    override fun connect(chapterId: Long): Flow<LiveSignal> = connectTo("api/chapters/$chapterId/live")

    fun connectTo(path: String, query: Map<String, String> = emptyMap()): Flow<LiveSignal> = channelFlow {
        val url = baseUrl.newBuilder().addPathSegments(path).apply { query.forEach(::addQueryParameter) }.build()
        val call = client.newCall(Request.Builder().url(url).header(ACCEPT_HEADER, EVENT_STREAM).build())

        launch(ioDispatcher) {
            relay(call)
            channel.close()
        }

        awaitClose { call.cancel() }
    }

    // A blocking read does not see the cancellation of its coroutine: cancelling the call is what interrupts it, and
    // the failure the read then throws is that cancellation, not a fault of the network.
    private suspend fun ProducerScope<LiveSignal>.relay(call: Call) {
        try {
            call.execute().use { response ->
                checkAccepted(response)
                send(LiveSignal.Opened)
                response.body.source().readServerSentEvents { event -> send(LiveSignal.Received(event)) }
            }
        } catch (error: IOException) {
            if (!call.isCanceled()) throw error
        }
    }


    private fun checkAccepted(response: Response) {
        val status = response.code
        val transient = status >= FIRST_SERVER_ERROR || status == HTTP_CLIENT_TIMEOUT || status == TOO_MANY_REQUESTS

        if (response.isSuccessful) return

        if (transient) throw IOException("The live stream answered HTTP $status")

        throw LiveStreamRefusedException(status)
    }
}
