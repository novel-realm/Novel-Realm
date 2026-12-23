package com.novelrealm.mobile.core.data.submission

import com.novelrealm.mobile.core.data.composer.DraftFolder
import com.novelrealm.mobile.core.network.ApiResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable

/** What a member writes before the server has it; [isEmpty] when nothing of it is worth keeping. */
internal interface UnsentDraft {
    val isEmpty: Boolean
}

/** A draft that is words alone. */
@Serializable
internal data class TextDraft(val text: String) : UnsentDraft {
    override val isEmpty: Boolean get() = text.isBlank()
}

@Serializable
private data class StoredDraft<D : Any, R : Any>(val draft: D, val pending: PendingSubmission<R>? = null)

/** How the drafts of one [place] of the app, and the requests they become, are written to the disk. */
internal class DraftFormat<D : UnsentDraft, R : Any>(val place: String, val draft: KSerializer<D>,
    val request: KSerializer<R>)

/**
 * The drafts of one place, each in its slot, on the disk with the key of a submission the server has not confirmed. A
 * late disk read cannot replace new typing, another target, or a submission already in flight.
 */
internal class DraftRecovery<D : UnsentDraft, R : Any>(
    private val drafts: DraftFolder?,
    private val scope: CoroutineScope,
    private val format: DraftFormat<D, R>,
) {
    private var reading: Job? = null
    private val serializer: KSerializer<StoredDraft<D, R>> = StoredDraft.serializer(format.draft, format.request)
    private val submissions = SubmissionKeys<R>()

    fun resume(slot: String, restore: (D) -> Unit) {
        stopReading()

        if (drafts == null) return

        reading = scope.launch {
            drafts.load(name(slot), serializer)?.let { saved ->
                saved.pending?.let { submissions.restore(slot, it) }
                restore(saved.draft)
            }
        }
    }

    fun stopReading() {
        reading?.cancel()
    }

    fun keep(slot: String, draft: D) {
        stopReading()

        if (draft.isEmpty) clear(slot)
        else drafts?.save(name(slot), serializer, StoredDraft(draft, submissions[slot]))
    }

    fun clear(slot: String) {
        submissions.forget(slot)
        drafts?.clear(name(slot))
    }

    fun isRetry(slot: String, request: R): Boolean = submissions[slot]?.request == request

    /**
     * A lost response must reuse the exact accepted key even when Android killed the process during the call. The call
     * outlives its screen: words sent as the member leaves reach the server, and only a failure brings them back.
     */
    suspend fun <T> send(slot: String, request: R, draft: D, submit: suspend (String) -> ApiResult<T>): ApiResult<T> =
        withContext(NonCancellable) { submitted(slot, request, draft, submit) }

    private suspend fun <T> submitted(slot: String, request: R, draft: D,
        submit: suspend (String) -> ApiResult<T>): ApiResult<T> {
        val attempt = submissions.prepare(slot, request)
        drafts?.save(name(slot), serializer, StoredDraft(draft, attempt))?.await()

        if (drafts?.isActive() == false) return ApiResult.Error(null, "Session ended")

        val result = submit(attempt.key)

        if (result is ApiResult.Success) clear(slot)
        else if (result.settlesSubmission) {
            submissions.forget(slot)
            drafts?.save(name(slot), serializer, StoredDraft(draft))
        }

        return result
    }

    private fun name(slot: String) = "${format.place}-$slot"
}
