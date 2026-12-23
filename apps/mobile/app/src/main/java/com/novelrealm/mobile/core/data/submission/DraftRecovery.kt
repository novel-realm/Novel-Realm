package com.novelrealm.mobile.core.data.submission

import com.novelrealm.mobile.core.data.composer.DraftFolder
import com.novelrealm.mobile.core.network.ApiResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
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
    private val screen = Any()
    private var reading: Job? = null
    private val serializer: KSerializer<StoredDraft<D, R>> = StoredDraft.serializer(format.draft, format.request)
    private val submissions = SubmissionKeys<R>()
    val lastWritten = LastWrittenSlots(drafts, format.place, screen)

    /** Each time another screen sends or erases a draft of this place, which this one may be showing. */
    val clearsElsewhere: Flow<*> =
        drafts?.clears?.filter { it.screen !== screen && it.file.name.startsWith(name("")) } ?: emptyFlow<Unit>()

    fun resume(slot: String, restore: (D) -> Unit) {
        stopReading()

        if (drafts == null) return

        reading = scope.launch { drafts.saved(slot)?.let(restore) }
    }

    /** Resumes what was last written in [field], a field several slots share, with its slot; else the field's own. */
    fun resumeLast(field: String, restore: (String, D) -> Unit) {
        stopReading()

        if (drafts == null) return

        reading = scope.launch {
            for (slot in listOfNotNull(lastWritten.of(field), field)) {
                drafts.saved(slot)?.let { return@launch restore(slot, it) }
            }
        }
    }

    fun stopReading() {
        reading?.cancel()
    }

    /** Keeps [draft] in [slot]. One [movedFrom] another slot leaves that one, with its unconfirmed submission. */
    fun keep(slot: String, draft: D, movedFrom: String? = null) {
        stopReading()
        movedFrom?.let { submissions[it] }?.let { submissions.restore(slot, it) }

        if (draft.isEmpty) clear(slot)
        else drafts?.save(name(slot), serializer, StoredDraft(draft, submissions[slot]), screen)

        movedFrom?.let(::clear)
    }

    fun clear(slot: String) {
        submissions.forget(slot)
        drafts?.clear(name(slot), screen)
    }

    /** Whether another screen sent or erased the draft of [slot] since it was last written. */
    fun clearedElsewhere(slot: String): Boolean =
        drafts?.lastTouch(name(slot))?.let { it.cleared && it.screen !== screen } == true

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
        drafts?.save(name(slot), serializer, StoredDraft(draft, attempt), screen)?.await()

        if (drafts?.isActive() == false) return ApiResult.Error(null, "Session ended")

        val result = submit(attempt.key)

        // The member may have come back on another screen, and gone on writing there or erased it all since.
        val takenOver = drafts?.lastTouch(name(slot))?.let { it.screen !== screen } == true

        when {
            !result.settlesSubmission -> Unit
            takenOver -> submissions.forget(slot)
            result is ApiResult.Success -> clear(slot)
            else -> {
                submissions.forget(slot)
                drafts?.save(name(slot), serializer, StoredDraft(draft), screen)
            }
        }

        return result
    }

    private suspend fun DraftFolder.saved(slot: String): D? =
        load(name(slot), serializer)?.takeUnless { clearedElsewhere(slot) }?.let { saved ->
            saved.pending?.let { submissions.restore(slot, it) }
            saved.draft
        }

    private fun name(slot: String) = "${format.place}-$slot"
}
