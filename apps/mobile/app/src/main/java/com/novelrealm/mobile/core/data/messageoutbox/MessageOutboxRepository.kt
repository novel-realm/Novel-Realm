package com.novelrealm.mobile.core.data.messageoutbox

import com.novelrealm.client.model.DirectMessageResponse
import com.novelrealm.mobile.core.data.card.prints.delivery.PrintSender
import com.novelrealm.mobile.core.data.messages.ConversationRepository
import com.novelrealm.mobile.core.data.messages.MessageRepository
import com.novelrealm.mobile.core.data.messagework.MessageRetries
import com.novelrealm.mobile.core.data.messagework.MessageWork
import com.novelrealm.mobile.core.data.messagework.ensureFor
import com.novelrealm.mobile.core.data.session.SessionScoped
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.isTransient
import com.novelrealm.mobile.core.network.map
import com.novelrealm.mobile.core.network.retryAfter
import java.net.HttpURLConnection.HTTP_UNAUTHORIZED
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch

private const val OUTCOMES_BUFFER = 16

internal data class OutboxServices(val messages: MessageRepository, val conversations: ConversationRepository,
    val cards: PrintSender = PrintSender.unavailable)

/**
 * The outbox lives in the application scope and writes each message to disk before its first request.
 * The messages of a conversation leave one after the other, in the order they were written, each under its own client
 * id, which the server stores once. One that fails for now holds back the next ones and goes again before them: on its
 * own, later and later while its conversation keeps failing, at once when the app opens or finds the network again,
 * which [online] tells, and through [work] once the app is closed. One that the server refuses waits for the member and
 * holds back none.
 *
 * The messages belong to the account that wrote them: when the session ends they stop leaving and wait on the device
 * for its next sign-in, so that no account sees or sends another's.
 */
internal class MessageOutboxRepository(
    private val scope: CoroutineScope,
    store: MessageOutboxStore,
    services: OutboxServices,
    private val work: MessageWork,
    signedIn: Flow<Boolean> = emptyFlow(),
) : SessionScoped {
    private val lock = Any()
    private val held = AccountMessages(store)
    private val cards = services.cards
    val messages = services.messages
    val firstMessages = FirstMessages(held, services.conversations, ::send)

    /** Changes with each sign-out and each change of account, which a delivery started before stops at. */
    private var session = 0
    private val deliveries = mutableMapOf<Long, Job>()
    private val resends = MessageRetries(scope) { synchronized(lock) { deliver(it) } }

    /** Positive keys name conversations. Until one opens, its first messages wait under the negated member id. */
    val unsent: StateFlow<Map<Long, UnsentMessages>> = held.unsent

    val account: Long? get() = held.owner

    private val settled = MutableSharedFlow<SendOutcome>(extraBufferCapacity = OUTCOMES_BUFFER)
    val outcomes: SharedFlow<SendOutcome> = settled.asSharedFlow()

    init {
        work.ensureFor(held)
        scope.launch { signedIn.collect { synchronized(lock) { follow() } } }
    }

    fun change(conversationId: Long, change: (UnsentMessages) -> UnsentMessages) {
        synchronized(lock) {
            follow()
            held.change(conversationId, change)
        }
    }

    /** Applies [change], such as a message more or one to try again, then sends what waits in the conversation. */
    fun send(conversationId: Long, change: (UnsentMessages) -> UnsentMessages) {
        synchronized(lock) {
            follow()
            held.change(conversationId, change)

            if (held.of(conversationId).next != null) held.owner?.let(work::renew)

            deliver(conversationId)
        }
    }

    /** Takes out the message [key], which no longer leaves unless [putBack] undoes it; null once it is leaving. */
    fun takeOut(conversationId: Long, key: String): TakenMessage? = synchronized(lock) {
        follow()

        val message = held.of(conversationId).pending.firstOrNull { it.key == key && !it.leaving } ?: return null

        held.change(conversationId) { it.without(setOf(key)) }

        TakenMessage(held.owner, conversationId, message)
    }

    /** The message [taken] out goes on, unless its account left: it is then gone, as after its deletion. */
    fun putBack(taken: TakenMessage) {
        synchronized(lock) {
            follow()

            if (taken.account == held.owner) send(taken.conversationId) { it.joinedBy(taken.message) }
        }
    }

    /** The app opens or the network is back: what waits leaves now, unless the server asked for a wait not over yet. */
    fun online() {
        synchronized(lock) {
            follow()

            val asked = resends.endPauses()

            (unsent.value.keys - asked).forEach(::deliver)
        }
    }

    override fun onSessionEnded() = synchronized(lock) { follow(null) }

    /**
     * Shows what the account signed in now has written, if another account held the outbox. The account is read under
     * the lock: a sign-out clears it before calling [onSessionEnded], which then comes after any switch to the old one.
     */
    private fun follow(account: Long? = held.signedIn) {
        if (account == held.owner) return

        deliveries.values.forEach(Job::cancel)
        deliveries.clear()
        resends.resetAll()
        session++
        held.open(account)
        firstMessages.sessionEnded()
        work.ensureFor(held)
    }

    /** Starts sending what waits in [conversationId], unless its messages are already leaving. */
    private fun deliver(conversationId: Long) {
        if (conversationId in deliveries) return

        val started = session
        val first = take(conversationId, started) ?: return
        val job = scope.launch(start = CoroutineStart.LAZY) {
            if (conversationId < 0) return@launch open(conversationId, started)

            var next: PendingMessage? = first

            while (next != null) {
                val saved = held.saved()
                ensureActive()

                // A refresh can confirm this key or close the conversation while the disk is busy.
                val pending = held.of(conversationId).next?.key == next.key
                val result = next.takeIf { pending && saved }?.let { entry ->
                    entry.send(conversationId, messages, cards) {
                        held.remember(conversationId, it, lock) { session == started }
                    }
                }

                val advance = !pending || settle(conversationId, next, result, started)
                next = if (advance) take(conversationId, started) else null
            }
        }

        deliveries[conversationId] = job
        job.start()
    }

    private suspend fun open(address: Long, started: Int) {
        val answer = firstMessages.open(address)

        synchronized(lock) {
            if (started != session) return

            deliveries.remove(address)
            firstMessages.settle(address, answer)

            if (held.of(address).next == null) resends.reset(address)
            else {
                resends.later(address, (answer as? ApiResult.Error)?.retryAfter)
                work.ensureFor(held)
            }

            if (answer is ApiResult.Success) deliver(answer.data)
        }
    }

    /** The next message to send, marked so; null once none is left or the session that wrote it ended. */
    private fun take(conversationId: Long, started: Int): PendingMessage? = synchronized(lock) {
        if (started != session) return null

        val next = held.of(conversationId).next

        if (next == null) deliveries.remove(conversationId)
        else held.change(conversationId) { it.marked(next.key, PendingMessage::sending) }

        next
    }

    /**
     * Applies the server's answer to [entry]; true when the next message may leave. The screen hears the outcome
     * before the message leaves the queue, so that it never shows neither.
     */
    private fun settle(conversationId: Long, entry: PendingMessage, result: ApiResult<DirectMessageResponse>?,
        started: Int): Boolean = synchronized(lock) {
        if (started != session) return false

        val outcome = result?.outcome(conversationId, held.of(conversationId))

        outcome?.let(settled::tryEmit)
        held.change(conversationId) { it.settled(entry.key, outcome) }

        when (outcome) {
            is SendOutcome.Sent -> resends.reset(conversationId)
            null -> {
                resends.later(conversationId, (result as? ApiResult.Error)?.retryAfter)
                work.ensureFor(held)
            }
            else -> Unit
        }

        val goesOn = outcome is SendOutcome.Sent || outcome is SendOutcome.Refused

        if (!goesOn) deliveries.remove(conversationId)

        goesOn
    }
}

/** Several sheets can send to one member before the server has given their conversation an id. */
internal class FirstMessages(private val held: AccountMessages, private val conversations: ConversationRepository,
    private val enqueue: (Long, (UnsentMessages) -> UnsentMessages) -> Unit) {
    private val waiting = ConcurrentHashMap<String, CompletableDeferred<ApiResult<Long>?>>()

    /** A null answer leaves delivery with the outbox, including when the session ended while opening. */
    suspend fun send(member: Long, entry: PendingMessage, author: Long?): ApiResult<Long>? {
        val answer = CompletableDeferred<ApiResult<Long>?>()
        enqueue(-member) { queue ->
            if (author == null || author != held.owner) {
                answer.complete(null)
                queue
            } else {
                waiting[entry.key] = answer
                queue.with(listOf(entry))
            }
        }

        return try {
            answer.await()
        } finally {
            waiting.remove(entry.key)
        }
    }

    fun sessionEnded() {
        val sheets = waiting.values.toList()
        waiting.clear()
        sheets.forEach { it.complete(null) }
    }

    suspend fun open(address: Long): ApiResult<Long>? {
        if (!held.saved()) return null

        currentCoroutineContext().ensureActive()

        return conversations.open(-address).map { it.id }
            .takeUnless { it is ApiResult.Error && it.code == HTTP_UNAUTHORIZED }
    }

    /** Only a sheet still waiting can take a failure back. Restored messages retry through the outbox. */
    fun settle(address: Long, answer: ApiResult<Long>?) {
        val sheets = held.of(address).leavingKeys.mapNotNull { key -> waiting.remove(key)?.let { key to it } }.toMap()

        when (answer) {
            is ApiResult.Success -> held.opened(address, answer.data)
            is ApiResult.Error -> held.change(address) { queue ->
                val kept = queue.without(sheets.keys)

                if (answer.isTransient) kept.markedLeaving(PendingMessage::postponed)
                else kept.markedLeaving { it.refused(answer) }
            }
            null -> held.change(address) { it.markedLeaving(PendingMessage::postponed) }
        }

        sheets.values.forEach { it.complete(answer) }
    }
}
