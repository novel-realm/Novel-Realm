package com.novelrealm.mobile.core.data.messagework

import com.novelrealm.mobile.core.data.messageoutbox.AccountMessages
import com.novelrealm.mobile.core.data.messageoutbox.MessageOutboxRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

private const val FIRST_RESEND_MILLIS = 5_000L
private const val LAST_RESEND_MILLIS = 300_000L

internal suspend fun MessageOutboxRepository.deliverAll(account: Long): Boolean {
    online()

    if (this.account != account) return true

    val answered = unsent.first { conversations -> conversations.values.none { it.leaving } }

    return this.account != account || answered.values.all { it.next == null }
}

internal fun MessageWork.ensureFor(held: AccountMessages) {
    held.owner?.takeIf { held.waiting }?.let(::ensure)
}

internal class MessageRetries(private val scope: CoroutineScope, private val send: (Long) -> Unit) {
    private val waiting = mutableMapOf<Long, Resend>()

    fun later(conversationId: Long, asked: Duration?) =
        waiting.getOrPut(conversationId) { Resend(scope) { send(conversationId) } }.later(asked)

    fun reset(conversationId: Long) {
        waiting.remove(conversationId)?.cancel()
    }

    /** Ends the pauses the app chose; the conversations the server asked to wait for stay in theirs. */
    fun endPauses(): Set<Long> {
        val asked = waiting.filterValues { it.asked }.keys.toSet()
        (waiting.keys - asked).forEach(::reset)

        return asked
    }

    fun resetAll() {
        waiting.values.forEach(Resend::cancel)
        waiting.clear()
    }
}

private class Resend(private val scope: CoroutineScope, private val send: () -> Unit) {
    private var job: Job? = null
    private var pause = FIRST_RESEND_MILLIS

    /** Whether the wait under way is the server's. */
    var asked = false
        private set

    fun later(serverWait: Duration?) {
        if (job?.isActive == true) return

        val wait = maxOf(pause.milliseconds, serverWait ?: Duration.ZERO)

        asked = serverWait != null
        pause = (pause * 2).coerceAtMost(LAST_RESEND_MILLIS)
        job = scope.launch {
            delay(wait)
            job = null
            asked = false
            send()
        }
    }

    fun cancel() {
        job?.cancel()
    }
}
