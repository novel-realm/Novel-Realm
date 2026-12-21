package com.novelrealm.mobile.feature.messages.thread

import com.novelrealm.client.model.ConversationStatus
import com.novelrealm.client.model.MessagingStreamResponse
import com.novelrealm.mobile.core.data.messages.ConversationRepository
import com.novelrealm.mobile.core.network.ApiResult
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val TYPING_TTL = 5000L
private const val TYPING_RENEWAL = 2400L

internal class ConversationSignals(private val updates: ConversationUpdates,
    private val chats: ConversationRepository, private val scope: CoroutineScope) {
    private var expiry: Job? = null
    private var quiet: Job? = null
    private var lastTyping = 0L
    private val receipt = Mutex()
    private var seen = 0L
    private var visible = false

    fun resume() { visible = true }

    fun pause() {
        visible = false
        stopTyping()
        expiry?.cancel()
        updates.submit { it.copy(typing = false) }
    }

    fun typed() {
        val current = updates.snapshot()
        val chat = current.chat?.takeIf { visible && current.canWrite && it.status == ConversationStatus.ACTIVE }
            ?: return

        if (current.draft.text.isBlank()) {
            stopTyping()

            return
        }

        val now = android.os.SystemClock.elapsedRealtime()

        if (lastTyping == 0L || now - lastTyping >= TYPING_RENEWAL) {
            lastTyping = now
            scope.launch { chats.typing(chat.id, true) }
        }

        quiet?.cancel()
        quiet = scope.launch { delay(TYPING_RENEWAL); stopTyping() }
    }

    fun stopTyping() {
        val id = updates.snapshot().chat?.id ?: return
        quiet?.cancel()

        if (lastTyping != 0L && !updates.snapshot().peerDeleted) scope.launch { chats.typing(id, false) }
        lastTyping = 0
    }

    fun received(event: MessagingStreamResponse) {
        expiry?.cancel()

        val until = event.expiresAt?.let(Instant::parse) ?: Instant.now().plusMillis(TYPING_TTL)
        val ttl = Duration.between(Instant.now(), until).toMillis().coerceIn(0L, TYPING_TTL)
        updates.submit { it.copy(typing = !it.peerDeleted && event.typing == true && ttl > 0) }

        if (updates.snapshot().typing) expiry = scope.launch {
            delay(ttl)
            updates.submit { it.copy(typing = false) }
        }
    }

    suspend fun read(messageId: Long) = receipt.withLock {
        val chat = updates.snapshot().chat ?: return@withLock

        val readable = chat.status == ConversationStatus.ACTIVE || chat.status == ConversationStatus.INCOMING_REQUEST

        if (!visible || !readable || messageId <= seen) return@withLock

        if (chats.read(chat.id, messageId) is ApiResult.Success) seen = messageId
    }
}
