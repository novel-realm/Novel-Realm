package com.novelrealm.mobile.core.data.quotecreation

import com.novelrealm.client.model.CreateQuoteRequest
import com.novelrealm.mobile.core.data.composer.DraftFolder
import com.novelrealm.mobile.core.data.composer.LocalDraftStore
import com.novelrealm.mobile.core.data.quotecreation.QuoteSubmission.State
import com.novelrealm.mobile.core.database.write.KeyedLocks
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.isTransient
import java.util.UUID
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer

private const val FILE_NAME = "quotes.json"

/** A « Citer » without answer: it may have made its quote, which [key] finds again. */
@Serializable
internal data class QuoteSubmission(
    val chapterId: Long,
    val request: CreateQuoteRequest,
    val key: String = UUID.randomUUID().toString(),
    val state: State = State.Sent,
) {
    /** Once [Failed] was said to the reader, only another « Citer » of these words sends it again. */
    @Serializable
    enum class State { Sent, Failed, Cancelled }
}

/**
 * The « Citer » the server has not answered, kept on the device with the drafts of the account: the app can be killed
 * during the call, or a quote taken back while nothing answers. [settle] ends them before the quotes are read again.
 */
internal class QuoteSubmissions(private val drafts: () -> LocalDraftStore? = { null }) {
    val chapterWrites = KeyedLocks<Long>()

    private val serializer = ListSerializer(QuoteSubmission.serializer())
    private val opening = Mutex()

    @Volatile
    private var folder: DraftFolder? = null

    @Volatile
    private var waiting = emptyList<QuoteSubmission>()

    // The answer to a call the previous account sent changes nothing: its device copy waits for its return.
    private val current: List<QuoteSubmission> get() = if (folder?.isActive() == false) emptyList() else waiting

    /** What to send for these words: the save still without answer under its own key, or a new one. */
    suspend fun open(
        chapterId: Long,
        request: CreateQuoteRequest,
        cancelled: () -> Boolean = { false },
    ): QuoteSubmission {
        load()

        // The reader can take it back while the account folder is opening, before cancel can find its key.
        val state = if (cancelled()) State.Cancelled else State.Sent
        val previous = find(chapterId, request)
        val submission = previous?.copy(state = state) ?: QuoteSubmission(chapterId, request, state = state)

        edit { list -> list.filterNot { it.key == submission.key } + submission }?.await()

        return submission
    }

    fun failed(chapterId: Long, request: CreateQuoteRequest) {
        find(chapterId, request)?.takeIf { it.state == State.Sent }?.let { mark(it, State.Failed) }
    }

    /** The reader takes back the quote of these words, whose id is not known yet. */
    fun cancel(chapterId: Long, request: CreateQuoteRequest) {
        find(chapterId, request)?.let { mark(it, State.Cancelled) }
    }

    fun isCancelled(chapterId: Long, request: CreateQuoteRequest): Boolean =
        find(chapterId, request)?.state == State.Cancelled

    fun close(submission: QuoteSubmission) {
        edit { list -> list.filterNot { it.key == submission.key } }
    }

    /** Sends again what a lost answer, a killed app or an ended session left open. No answer leaves it for later. */
    suspend fun settle(send: suspend (QuoteSubmission) -> ApiResult<*>) {
        load()

        for (left in current.filter { it.state != State.Failed }) {
            val result = chapterWrites.withLock(left.chapterId) {
                current.find { it.key == left.key && it.state != State.Failed }?.let { send(it) }
            }

            if (result is ApiResult.Error && result.isTransient) return
        }
    }

    private fun find(chapterId: Long, request: CreateQuoteRequest) =
        current.find { it.chapterId == chapterId && it.request == request }

    private fun mark(submission: QuoteSubmission, state: State) {
        edit { list -> list.map { if (it.key == submission.key) it.copy(state = state) else it } }
    }

    private suspend fun load() = opening.withLock {
        val opened = drafts()?.open()

        if (opened?.owner != folder?.owner) {
            waiting = opened?.load(FILE_NAME, serializer).orEmpty()
            folder = opened
        }
    }

    @Synchronized
    private fun edit(change: (List<QuoteSubmission>) -> List<QuoteSubmission>): Deferred<Boolean?>? {
        if (folder?.isActive() == false) return null

        waiting = change(waiting)

        return folder?.save(FILE_NAME, serializer, waiting.filter { it.state != State.Failed }.ifEmpty { null })
    }
}
