package com.novelrealm.mobile.core.data.submission

import com.novelrealm.mobile.core.network.ApiResult
import java.util.UUID
import kotlinx.serialization.Serializable

@Serializable
internal data class PendingSubmission<R : Any>(val request: R, val key: String)

/**
 * One key per unacknowledged draft in this composer. A retry sends the same key even after a refresh, while new
 * words, attachments or a new message after success start a separate submission. Drafts coexist by target.
 */
internal class SubmissionKeys<R : Any> {
    private val pending = mutableMapOf<String, PendingSubmission<R>>()

    operator fun get(slot: String) = pending[slot]

    fun restore(slot: String, submission: PendingSubmission<R>) {
        pending.putIfAbsent(slot, submission)
    }

    fun prepare(slot: String, request: R): PendingSubmission<R> =
        pending[slot]?.takeIf { it.request == request }
            ?: PendingSubmission(request, UUID.randomUUID().toString()).also { pending[slot] = it }

    fun forget(slot: String) {
        pending.remove(slot)
    }
}

/** A terminal reply leaves the draft visible. A new tap then represents a new submission, never an automatic retry. */
internal val ApiResult<*>.settlesSubmission: Boolean
    get() = this is ApiResult.Success || this is ApiResult.Error &&
        (reason == "RESOURCE_GONE" || reason == "REQUEST_CONFLICT")
