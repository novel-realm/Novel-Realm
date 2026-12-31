package com.novelrealm.mobile.core.data.comments.draft

import com.novelrealm.client.model.GifResponse
import com.novelrealm.client.model.PassageCommentResponse
import com.novelrealm.mobile.core.data.composer.DraftFolder
import com.novelrealm.mobile.core.data.submission.DraftFormat
import com.novelrealm.mobile.core.data.submission.DraftRecovery
import com.novelrealm.mobile.core.data.submission.UnsentDraft
import com.novelrealm.mobile.core.ui.comment.discussion.CommentInput
import com.novelrealm.mobile.core.ui.comment.discussion.ComposerTarget
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionUiState
import com.novelrealm.mobile.core.ui.comment.discussion.MAX_COMMENT_LENGTH
import kotlinx.coroutines.CoroutineScope
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable

internal const val NEW_COMMENT = "new"

/** The reply field reads older drafts. New replies save only the ids and name in answers. */
@Serializable
internal data class CommentDraft(
    val text: String,
    val mentions: Map<Long, String> = emptyMap(),
    val gif: GifResponse? = null,
    val spoiler: Boolean = false,
    val reply: PassageCommentResponse? = null,
    val answers: ComposerTarget.Reply? = null,
) : UnsentDraft {
    override val isEmpty: Boolean get() = !spoiler && text.isBlank() && gif == null
}

internal fun <R : Any> commentDrafts(folder: DraftFolder?, place: String, scope: CoroutineScope,
    request: KSerializer<R>): DraftRecovery<CommentDraft, R> = DraftRecovery(folder, scope,
    DraftFormat(place, CommentDraft.serializer(), request))

internal val ComposerTarget.slot: String
    get() = when (this) {
        ComposerTarget.NewThread -> NEW_COMMENT
        is ComposerTarget.Reply -> "reply-$rootId-$toCommentId"
        is ComposerTarget.Edit -> "edit-${comment.id}"
    }

internal fun DiscussionUiState.toCommentDraft(mentions: Map<Long, String>) =
    CommentDraft(draft, mentions, attachedGif, spoiler, answers = target as? ComposerTarget.Reply)

internal fun DiscussionUiState.withRecovered(draft: CommentDraft) = copy(
    draft = draft.text, caret = draft.caretFrom(this.draft, caret), attachedGif = draft.gif, spoiler = draft.spoiler,
)

internal fun CommentDraft.caretFrom(shown: String, caret: Int): Int = if (text == shown) caret else text.length

internal fun CommentDraft.differsFrom(shown: CommentDraft): Boolean =
    copy(reply = null, answers = null) != shown.copy(reply = null, answers = null)

internal fun ComposerTarget.reads(text: String, spoiler: Boolean): Boolean =
    this is ComposerTarget.Edit && comment.body == text && comment.spoiler == spoiler

internal class CommentField(
    val name: String = NEW_COMMENT,
    val slot: (ComposerTarget) -> String = { it.slot },
    val countChanged: (Int) -> Unit = {},
    val input: CommentInput? = CommentInput(MAX_COMMENT_LENGTH),
    val recount: (() -> Unit)? = null,
)
