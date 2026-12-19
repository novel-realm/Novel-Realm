package com.novelrealm.mobile.feature.reader.comment.composer

import com.novelrealm.client.model.GifResponse
import com.novelrealm.client.model.PassageCommentResponse
import com.novelrealm.mobile.core.data.composer.DraftFolder
import com.novelrealm.mobile.core.data.submission.PendingSubmission
import com.novelrealm.mobile.core.data.submission.SubmissionKeys
import com.novelrealm.mobile.core.data.submission.settlesSubmission
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.feature.reader.comment.discussion.ChapterCommentsUiState
import com.novelrealm.mobile.feature.reader.comment.discussion.ComposerTarget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.KSerializer

/** Only the writer's work belongs on disk. A passage reply stores a redacted target until the thread loads. */
@Serializable
internal data class CommentDraft(
    val text: String,
    val mentions: Map<Long, String>,
    val gif: GifResponse?,
    val spoiler: Boolean = false,
    val reply: PassageCommentResponse? = null,
)

@Serializable
private data class StoredComment<R : Any>(val draft: CommentDraft, val pending: PendingSubmission<R>? = null)

/** A late disk read cannot replace new typing, another target, or a submission already in flight. */
internal class CommentDraftRecovery<R : Any>(
    private val drafts: DraftFolder?,
    private val chapterId: Long,
    private val scope: CoroutineScope,
    request: KSerializer<R>,
) {
    private var reading: Job? = null
    private val serializer: KSerializer<StoredComment<R>> = StoredComment.serializer(request)
    private val submissions = SubmissionKeys<R>()

    fun resume(slot: String, restore: (CommentDraft) -> Unit) {
        stopReading()

        if (drafts == null || chapterId <= 0) return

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

    fun keep(slot: String, draft: CommentDraft) {
        stopReading()

        if (chapterId <= 0) return

        if (draft.text.isBlank() && draft.gif == null) clear(slot)
        else drafts?.save(name(slot), serializer, StoredComment(draft, submissions[slot]))
    }

    fun clear(slot: String) {
        submissions.forget(slot)
        drafts?.clear(name(slot))
    }

    fun isRetry(slot: String, request: R): Boolean = submissions[slot]?.request == request

    /** A lost response must reuse the exact accepted key even when Android killed the process during the call. */
    suspend fun <T> send(slot: String, request: R, draft: CommentDraft,
        submit: suspend (String) -> ApiResult<T>): ApiResult<T> {
        val attempt = submissions.prepare(slot, request)
        drafts?.save(name(slot), serializer, StoredComment(draft, attempt))?.await()

        if (drafts?.isActive() == false) return ApiResult.Error(null, "Session ended")

        val result = submit(attempt.key)

        if (result is ApiResult.Success) clear(slot)
        else if (result.settlesSubmission) {
            submissions.forget(slot)
            drafts?.save(name(slot), serializer, StoredComment(draft))
        }

        return result
    }

    private fun name(slot: String) = "chapter-$chapterId-$slot"
}

internal val ComposerTarget.slot: String
    get() = when (this) {
        ComposerTarget.NewThread -> "new"
        is ComposerTarget.Reply -> "reply-$rootId-$toCommentId"
        is ComposerTarget.Edit -> "edit-${comment.id}"
    }

internal fun ChapterCommentsUiState.withRecovered(draft: CommentDraft) = copy(
    draft = draft.text, caret = draft.text.length, attachedGif = draft.gif,
)
