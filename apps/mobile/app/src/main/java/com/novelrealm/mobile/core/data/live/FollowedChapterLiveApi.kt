package com.novelrealm.mobile.core.data.live

import com.novelrealm.mobile.core.network.ApiResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException
import java.net.HttpURLConnection.HTTP_CONFLICT

private const val DISCUSSION_EVENT = "discussion"
private const val BELL_EVENT = "notification"
private const val FIRST_SERVER_ERROR = 500

// Events wait here for the collectors that are slower than the stream; past it the oldest go, as a missed change does.
private const val EVENT_BUFFER = 64

private val LIVE_JSON = Json { ignoreUnknownKeys = true }

/** Where the bell of the member stands: the highest number of its lines, and how many of them are unread. */
@Serializable
data class BellChange(val seq: Long, val unreadCount: Long)

/** Null for data this version cannot read, which the bell then asks the server for. */
private fun ServerSentEvent.bellChange(): BellChange? = try {
    LIVE_JSON.decodeFromString<BellChange>(data)
} catch (_: SerializationException) {
    null
}

/** The chapter a `discussion` event of the messaging stream is about. */
@Serializable
private class FollowedChapterEvent(val chapterId: Long? = null)

/**
 * What the messaging stream of the app delivers, for the features that ride on it rather than open a stream of their
 * own: each opening of it, which a feature answers by asking the server to send it its events again, and its events.
 */
class LiveStreamTap {

    private val openings = MutableStateFlow<Long?>(null)
    private val received = MutableSharedFlow<ServerSentEvent>(
        extraBufferCapacity = EVENT_BUFFER,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    /** A new number at each opening of the stream, and null while it is closed. */
    val opened: StateFlow<Long?> = openings.asStateFlow()

    val events: SharedFlow<ServerSentEvent> = received.asSharedFlow()

    /**
     * Where the bell stands after each change of it, and null at each opening of the stream, whose silence may have
     * missed some, without keeping the socket open in the background.
     */
    val bellChanges: Flow<BellChange?> = merge(
        opened.filterNotNull().map { null },
        events.filter { it.name == BELL_EVENT }.map { it.bellChange() },
    )

    /** [connection], whose openings and events this tap shows as they pass. */
    fun watch(connection: Flow<LiveSignal>): Flow<LiveSignal> = connection
        .onEach { signal ->
            when (signal) {
                LiveSignal.Opened -> openings.update { (it ?: 0L) + 1 }
                is LiveSignal.Received -> received.tryEmit(signal.event)
            }
        }
        .onCompletion { openings.value = null }
}

/**
 * [ChapterLiveApi] over the messaging stream of the app, rather than a connection per chapter, which held a slot of
 * the server per chapter open on top of the messaging one: while [connect] is collected, the stream stays open by
 * [keepOpen], and the server sends it the events of the chapter after [follow], again at each opening of the stream.
 *
 * [follow] failing with a conflict, the server not knowing the stream yet, or without an answer, fails the
 * connection with an [IOException], which the caller retries; with another status, such as 404, it is refused. The
 * end of the collection asks the server, in [scope], to stop sending the chapter's events.
 */
class FollowedChapterLiveApi(
    private val tap: LiveStreamTap,
    private val keepOpen: Flow<*>,
    private val follow: suspend (chapterId: Long) -> ApiResult<Unit>,
    private val unfollow: suspend (chapterId: Long) -> Unit,
    private val scope: CoroutineScope,
) : ChapterLiveApi {

    override fun connect(chapterId: Long): Flow<LiveSignal> = channelFlow {
        launch { keepOpen.collect {} }

        launch(start = CoroutineStart.UNDISPATCHED) {
            tap.events.collect { event -> if (event.isAbout(chapterId)) send(LiveSignal.Received(event)) }
        }

        try {
            tap.opened.filterNotNull().collect {
                failureOf(follow(chapterId))?.let { failure -> throw failure }
                send(LiveSignal.Opened)
            }
        } finally {
            scope.launch { unfollow(chapterId) }
        }
    }

    private fun failureOf(result: ApiResult<Unit>): Exception? {
        if (result !is ApiResult.Error) return null

        val status = result.code

        return when {
            status == null -> IOException("Following the chapter failed: ${result.message}")
            status == HTTP_CONFLICT || status >= FIRST_SERVER_ERROR ->
                IOException("Following the chapter answered HTTP $status")
            else -> LiveStreamRefusedException(status)
        }
    }

    private fun ServerSentEvent.isAbout(chapterId: Long): Boolean {
        if (name != DISCUSSION_EVENT) return false

        val event = try {
            LIVE_JSON.decodeFromString<FollowedChapterEvent>(data)
        } catch (_: SerializationException) {
            null
        }

        return event?.chapterId == chapterId
    }
}
