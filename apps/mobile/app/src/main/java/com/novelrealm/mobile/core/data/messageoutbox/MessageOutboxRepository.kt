package com.novelrealm.mobile.core.data.messageoutbox

import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.DirectMessageResponse
import com.novelrealm.mobile.core.data.card.prints.delivery.PrintSender
import com.novelrealm.mobile.core.data.messagecache.readOnly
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
 * The application saves each message and its client id before sending it in order within its conversation.
 * A temporary failure holds up the queue until a retry, [online] or [work]. A refusal waits for the member
 * and lets the next message leave. Signing out stops delivery until the same account returns.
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
    val firstMessages = FirstMessages(services.conversations)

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

    fun change(conversationId: Long, change: (UnsentMessages) -> UnsentMessages) = synchronized(lock) {
        follow()
        held.change(conversationId, change)
    }

    /** Applies [change], such as a message more or one to try again, then sends what waits in the conversation. */
    fun send(conversationId: Long, change: (UnsentMessages) -> UnsentMessages) = synchronized(lock) {
        follow()
        held.change(conversationId, change)

        if (held.of(conversationId).next != null) held.owner?.let(work::renew)

        deliver(conversationId)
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

    /** Read the account under the lock so signing out cannot race a switch back to the old account. */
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
            if (conversationId < 0) return@launch firstMessages.open(conversationId)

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

    /** Several sheets may be waiting for the same conversation while the inbox or the profile learns its id. */
    inner class FirstMessages(private val conversations: ConversationRepository) {
        private val waiting = ConcurrentHashMap<String, CompletableDeferred<ApiResult<Long>?>>()

        /** A null answer leaves delivery with the outbox, including when the session ended while opening. */
        suspend fun send(member: Long, entry: PendingMessage, author: Long?): ApiResult<Long>? {
            val answer = CompletableDeferred<ApiResult<Long>?>()
            this@MessageOutboxRepository.send(-member) { queue ->
                if (author == null || author != account) {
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

        fun attach(chat: DirectConversationResponse, author: Long?) =
            attach(chat.member.id, chat.id, author, chat.member.takeIf { chat.readOnly })

        fun attach(member: Long, id: Long, author: Long?, closed: DirectMemberResponse? = null) = synchronized(lock) {
            val address = -member

            if (address !in unsent.value || author != held.signedIn || author != account) return@synchronized

            deliveries.remove(address)?.cancel()
            settle(address, ApiResult.Success(id), closed)
        }

        suspend fun open(address: Long) {
            val opening = currentCoroutineContext()[Job]
            val answer = request(address)

            synchronized(lock) {
                if (deliveries[address] !== opening) return

                deliveries.remove(address)
                settle(address, answer)
            }
        }

        private suspend fun request(address: Long): ApiResult<Long>? {
            if (!held.saved()) return null

            currentCoroutineContext().ensureActive()

            return conversations.open(-address).map { it.id }
                .takeUnless { it is ApiResult.Error && it.code == HTTP_UNAUTHORIZED }
        }

        private fun settle(address: Long, answer: ApiResult<Long>?, closed: DirectMemberResponse? = null) {
            val first = held.of(address)
            val sheets = first.leavingKeys.mapNotNull { key -> waiting.remove(key)?.let { key to it } }.toMap()

            when (answer) {
                is ApiResult.Success -> held.opened(address, answer.data, closed)
                is ApiResult.Error -> held.change(address) { queue ->
                    val kept = queue.without(sheets.keys)

                    if (answer.isTransient) kept.markedLeaving(PendingMessage::postponed)
                    else kept.markedLeaving { it.refused(answer) }
                }
                null -> held.change(address) { it.markedLeaving(PendingMessage::postponed) }
            }

            sheets.values.forEach { it.complete(answer) }

            if (held.of(address).next == null) resends.reset(address)
            else {
                resends.later(address, (answer as? ApiResult.Error)?.retryAfter)
                work.ensureFor(held)
            }

            if (answer is ApiResult.Success && closed == null && first.next != null) deliver(answer.data)
        }
    }
}
