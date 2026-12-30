package com.novelrealm.mobile.core.data.messages

import com.novelrealm.client.api.MessagingStreamApi
import com.novelrealm.client.model.EventKind
import com.novelrealm.client.model.MessagingStreamResponse
import com.novelrealm.client.model.UnreadResponse
import com.novelrealm.mobile.core.data.live.LiveSignal
import com.novelrealm.mobile.core.data.live.LiveStreamRefusedException
import com.novelrealm.mobile.core.data.live.OkHttpLiveStream
import com.novelrealm.mobile.core.data.live.ReconnectionPolicy
import com.novelrealm.mobile.core.data.liveburst.inBursts
import com.novelrealm.mobile.core.data.session.InstallationStore
import com.novelrealm.mobile.core.data.session.SessionScoped
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.safeApiCall
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.shareIn
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

private const val STREAM_PATH = "api/messaging/stream"
private const val DEVICE_PARAMETER = "device"

// Long enough to outlive a rotation or a hop between the shell and a messages screen, which stop and start collecting.
private val KEEP_AFTER_LAST_COLLECTOR = 5.seconds

/** A burst of messages, or a message and its receipts, is waited out this long: too short to be felt in a talk. */
private val QUIET_PERIOD = 200.milliseconds

/** Both openings and access changes refresh the screens. Only an opening calls for a delivery check. */
internal data class MessagingUpdate(val event: MessagingStreamResponse, val opened: Boolean)

/**
 * The messaging stream of this installation. Its id is read as the stream opens, off the main thread, and lets the
 * server replace the stream this device opened before rather than evict another device of the account.
 */
fun OkHttpLiveStream.messagingStream(installation: InstallationStore): Flow<LiveSignal> = flow {
    emitAll(connectTo(STREAM_PATH, mapOf(DEVICE_PARAMETER to installation.id())))
}

/**
 * One stream for the whole process, however many screens collect [events]: the shell, the session of the activity,
 * the mailbox and the conversation share it.
 */
class MessagingLiveRepository(
    private val api: MessagingStreamApi,
    connection: Flow<LiveSignal>,
    private val json: Json,
    private val scope: CoroutineScope,
    timeSource: TimeSource = TimeSource.Monotonic,
    signedIn: Flow<Boolean> = flowOf(true),
) : SessionScoped {
    private val unreadLock = Any()
    private var unreadCall: Deferred<ApiResult<UnreadResponse>>? = null
    private val mutableUnreadConversations = MutableStateFlow(0L)

    /** The envelope and the tab dot follow the counts refreshed by the messaging screens while the feed is away. */
    val unreadConversations = mutableUnreadConversations.asStateFlow()

    // A listener for alerts must not keep the live connection open after the screens stop collecting.
    private val alerts = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val alertChanges = alerts.asSharedFlow()

    private var changes = 0L

    private val stream: Flow<MessagingUpdate> = flow {
        val policy = ReconnectionPolicy(timeSource = timeSource)

        while (true) {
            try {
                connection.collect { signal ->
                    when (signal) {
                        LiveSignal.Opened -> {
                            policy.opened()
                            publish(MessagingStreamResponse(null, null, EventKind.REFRESH, null, null), opened = true)
                        }
                        is LiveSignal.Received -> if (signal.event.name == "messaging") {
                            decode(signal.event.data)?.let { publish(it) }
                        }
                    }
                }
            } catch (_: IOException) {
                // The stream has no replay cursor. Refresh on reconnect to cover missed messages.
            } catch (_: LiveStreamRefusedException) {
                return@flow
            }

            delay(policy.nextDelay())
        }
    }

    private val online = MutableStateFlow(true)

    /** Losing the network cancels the socket or its retry delay. The next network starts a fresh connection. */
    fun networkChanged(available: Boolean) {
        online.value = available
    }

    // The stream outlives its last collector for a while: one opened before a sign-out would carry on as the account
    // that signed out, so it follows the session rather than its collectors alone.
    private val updates = channelFlow {
        signedIn.combine(online) { session, available -> session && available }
            .distinctUntilChanged()
            .collectLatest { connect -> if (connect) stream.collect { send(it) } }
    }.shareIn(scope, SharingStarted.WhileSubscribed(KEEP_AFTER_LAST_COLLECTOR.inWholeMilliseconds))

    val events = updates.map { it.event }
    private val refreshes = updates.filter { it.event.kind != EventKind.TYPING }
    internal val sessionBursts = refreshes.inBursts(QUIET_PERIOD)

    /** Groups this screen's [local] changes with their live events, whichever arrives first. */
    fun bursts(local: Flow<MessagingStreamResponse> = emptyFlow()): Flow<Set<MessagingStreamResponse>> =
        merge(refreshes.map { it.event }, local).inBursts(QUIET_PERIOD)

    /**
     * The unread counts. Every collector of [events] asks for them on the same event: a call that finds one on its way,
     * sent since the last event, waits for its answer instead of sending another. One sent before the event may answer
     * with the counts from before the change the event announces, so it is not shared; nor is one sent before a change
     * of the member's own, which no event announces and [changed] tells.
     */
    suspend fun unread(changed: Boolean = false): ApiResult<UnreadResponse> {
        val call = synchronized(unreadLock) {
            if (changed) invalidateUnread()

            unreadCall?.takeIf { it.isActive } ?: askUnread(changes).also { unreadCall = it }
        }

        return call.await()
    }

    private fun askUnread(revision: Long) = scope.async {
        val result = safeApiCall { api.unread() }

        if (result is ApiResult.Success) synchronized(unreadLock) {
            if (revision == changes) mutableUnreadConversations.value = result.data.unreadConversationCount
        }

        result
    }

    override fun onSessionEnded() {
        synchronized(unreadLock) {
            invalidateUnread()
            mutableUnreadConversations.value = 0L
        }
    }

    private fun invalidateUnread() {
        changes++
        unreadCall = null
    }

    private suspend fun FlowCollector<MessagingUpdate>.publish(event: MessagingStreamResponse,
        opened: Boolean = false) {
        if (event.kind != EventKind.TYPING) synchronized(unreadLock) { invalidateUnread() }

        if (event.kind != EventKind.TYPING) alerts.tryEmit(Unit)

        emit(MessagingUpdate(event, opened))
    }

    private fun decode(data: String): MessagingStreamResponse? = try {
        json.decodeFromString<MessagingStreamResponse>(data)
    } catch (_: SerializationException) {
        null
    }
}
