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

/** The field a new comment on the chapter is written in, and the slot of that comment. */
internal const val CHAPTER_FIELD = "new"

/**
 * Only the writer's work belongs on disk. A passage reply stores its target without its words, for the name of the
 * member until the thread loads; a reply under the chapter the person it [answers], whose comment may lie on a page
 * that is not read yet.
 */
@Serializable
internal data class CommentDraft(
    val text: String,
    val mentions: Map<Long, String>,
    val gif: GifResponse?,
    val spoiler: Boolean = false,
    val reply: PassageCommentResponse? = null,
    val answers: ComposerTarget.Reply? = null,
) : UnsentDraft {
    override val isEmpty: Boolean get() = text.isBlank() && gif == null
}

/** The comments of [chapterId] being written, each kept for the message or the passage it answers. */
internal fun <R : Any> commentDrafts(folder: DraftFolder?, chapterId: Long, scope: CoroutineScope,
    request: KSerializer<R>): DraftRecovery<CommentDraft, R> = DraftRecovery(folder?.takeIf { chapterId > 0 }, scope,
    DraftFormat("chapter-$chapterId", CommentDraft.serializer(), request))

internal val ComposerTarget.slot: String
    get() = when (this) {
        ComposerTarget.NewThread -> CHAPTER_FIELD
        is ComposerTarget.Reply -> "reply-$rootId-$toCommentId"
        is ComposerTarget.Edit -> "edit-${comment.id}"
    }

internal fun ChapterCommentsUiState.toCommentDraft(mentions: Map<Long, String>) =
    CommentDraft(draft, mentions, attachedGif, answers = target as? ComposerTarget.Reply)

internal fun ChapterCommentsUiState.withRecovered(draft: CommentDraft) = copy(
    draft = draft.text, caret = draft.caretFrom(this.draft, caret), attachedGif = draft.gif,
)

/** The caret goes to the end of recovered words, and stays where it was in the words already [shown]. */
internal fun CommentDraft.caretFrom(shown: String, caret: Int): Int = if (text == shown) caret else text.length

/** Whether what will be sent differs, whoever it answers: the words, their mentions, the GIF or the spoiler mark. */
internal fun CommentDraft.differsFrom(shown: CommentDraft): Boolean =
    copy(reply = null, answers = null) != shown.copy(reply = null, answers = null)

/** True once an edit is back to the [text] the comment already has: there is no change left to keep. */
internal fun ComposerTarget.reads(text: String): Boolean = this is ComposerTarget.Edit && comment.body == text
