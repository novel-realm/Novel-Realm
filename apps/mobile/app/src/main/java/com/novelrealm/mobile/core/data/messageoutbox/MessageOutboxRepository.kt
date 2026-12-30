package com.novelrealm.mobile.core.data.messageoutbox

import com.novelrealm.client.model.DirectMessageResponse
import com.novelrealm.mobile.core.data.card.prints.delivery.PrintSender
import com.novelrealm.mobile.core.data.messages.MessageRepository
import com.novelrealm.mobile.core.data.messagework.MessageRetries
import com.novelrealm.mobile.core.data.messagework.MessageWork
import com.novelrealm.mobile.core.data.messagework.ensureFor
import com.novelrealm.mobile.core.data.session.SessionScoped
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.retryAfter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch

private const val OUTCOMES_BUFFER = 16

/**
 * What the member writes in their conversations until the server has it, in the scope of the application and on the
 * device: neither leaving a conversation nor the end of the process loses its field or its messages.
 *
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
    val messages: MessageRepository,
    private val work: MessageWork,
    signedIn: Flow<Boolean> = emptyFlow(),
    private val cards: PrintSender = PrintSender.unavailable,
) : SessionScoped {
    private val lock = Any()
    private val held = AccountMessages(store)

    /** Changes with each sign-out and each change of account, which a delivery started before stops at. */
    private var session = 0
    private val deliveries = mutableMapOf<Long, Job>()
    private val resends = MessageRetries(scope) { synchronized(lock) { deliver(it) } }

    /** By the id of the conversation; one with nothing unsent has no entry. */
    val unsent: StateFlow<Map<Long, UnsentMessages>> = held.unsent

    val account: Long? get() = held.owner

    private val settled = MutableSharedFlow<SendOutcome>(extraBufferCapacity = OUTCOMES_BUFFER)
    val outcomes: SharedFlow<SendOutcome> = settled.asSharedFlow()

    init {
        work.ensureFor(held)
        scope.launch { signedIn.collect { follow() } }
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

    override fun onSessionEnded() {
        synchronized(lock) { switchTo(null) }
    }

    /**
     * Shows what the account signed in now has written, if another account held the outbox. The account is read under
     * the lock: a sign-out clears it before calling [onSessionEnded], which then comes after any switch to the old one.
     */
    private fun follow() {
        synchronized(lock) {
            val signedIn = held.signedIn

            if (signedIn != held.owner) switchTo(signedIn)
        }
    }

    private fun switchTo(account: Long?) {
        deliveries.values.forEach(Job::cancel)
        deliveries.clear()
        resends.resetAll()
        session++
        held.open(account)
        work.ensureFor(held)
    }

    /** Starts sending what waits in [conversationId], unless its messages are already leaving. */
    private fun deliver(conversationId: Long) {
        if (conversationId in deliveries) return

        val started = session
        val first = take(conversationId, started) ?: return
        val job = scope.launch(start = CoroutineStart.LAZY) {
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
}
