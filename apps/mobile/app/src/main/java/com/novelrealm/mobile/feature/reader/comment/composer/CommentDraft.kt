package com.novelrealm.mobile.feature.reader.comment.composer

import com.novelrealm.client.model.GifResponse
import com.novelrealm.client.model.PassageCommentResponse
import com.novelrealm.mobile.core.data.composer.DraftFolder
import com.novelrealm.mobile.core.data.submission.DraftFormat
import com.novelrealm.mobile.core.data.submission.DraftRecovery
import com.novelrealm.mobile.core.data.submission.UnsentDraft
import com.novelrealm.mobile.feature.reader.comment.discussion.ChapterCommentsUiState
import com.novelrealm.mobile.feature.reader.comment.discussion.ComposerTarget
import kotlinx.coroutines.CoroutineScope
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
) : UnsentDraft {
    override val isEmpty: Boolean get() = text.isBlank() && gif == null
}

/** The comments of [chapterId] being written, each kept for the message or the passage it answers. */
internal fun <R : Any> commentDrafts(folder: DraftFolder?, chapterId: Long, scope: CoroutineScope,
    request: KSerializer<R>): DraftRecovery<CommentDraft, R> = DraftRecovery(folder?.takeIf { chapterId > 0 }, scope,
    DraftFormat("chapter-$chapterId", CommentDraft.serializer(), request))

internal val ComposerTarget.slot: String
    get() = when (this) {
        ComposerTarget.NewThread -> "new"
        is ComposerTarget.Reply -> "reply-$rootId-$toCommentId"
        is ComposerTarget.Edit -> "edit-${comment.id}"
    }

internal fun ChapterCommentsUiState.withRecovered(draft: CommentDraft) = copy(
    draft = draft.text, caret = draft.text.length, attachedGif = draft.gif,
)

/** True once an edit is back to the [text] the comment already has: there is no change left to keep. */
internal fun ComposerTarget.reads(text: String): Boolean = this is ComposerTarget.Edit && comment.body == text
