package com.novelrealm.mobile.core.ui.comment.discussion

import com.novelrealm.mobile.core.ui.comment.thread.containsComment
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.comment.thread.ThreadComment
import com.novelrealm.mobile.core.ui.mention.replaceMention
import com.novelrealm.mobile.core.ui.mentionpicker.MentionSuggestionsUiState
import kotlinx.serialization.Serializable

sealed interface ComposerTarget {
    data object NewThread : ComposerTarget

    @Serializable
    data class Reply(val rootId: Long, val toPseudo: String?, val toCommentId: Long = rootId) : ComposerTarget

    data class Edit(val comment: ThreadComment, val rootId: Long?) : ComposerTarget
}

internal fun commentsTitle(count: Long): UiText = if (count > 0) {
    UiText.Plural(R.plurals.reader_comment_count_title, count.toInt())
} else {
    UiText.Resource(R.string.reader_passage_title)
}

internal fun DiscussionUiState.afterComposer(action: DiscussionAction.Composer): DiscussionUiState {
    if (resumesDraft(action)) return copy(composerOpen = true)

    return when (action) {
        DiscussionAction.OpenComposer -> copy(composerOpen = true)
        DiscussionAction.StartNewThread -> withComposerOpen(ComposerTarget.NewThread, draft = "")
        is DiscussionAction.StartReply -> withComposerOpen(
            target = ComposerTarget.Reply(action.rootId, action.toPseudo, action.toCommentId),
            draft = action.mentionedPseudo?.let { "@$it " }.orEmpty(),
        )
        is DiscussionAction.StartEdit ->
            withComposerOpen(ComposerTarget.Edit(action.comment, action.rootId), action.comment.body)
                .copy(spoiler = action.comment.spoiler)
        DiscussionAction.CloseComposer -> withComposerClosed()
        DiscussionAction.CancelComposer ->
            if (target == ComposerTarget.NewThread) withComposerClosed() else withComposerClosed().withDraftCleared()
        is DiscussionAction.DraftChange -> afterDraftChange(action)
    }
}

private fun DiscussionUiState.afterDraftChange(action: DiscussionAction.DraftChange) =
    when (action) {
        DiscussionAction.ToggleSpoiler -> copy(spoiler = !spoiler)
        is DiscussionAction.ChangeDraft -> copy(draft = action.draft, caret = action.caret, sendError = null)
        is DiscussionAction.PickMention ->
            replaceMention(draft, caret, action.user.pseudo).let { edit ->
                copy(draft = edit.text, caret = edit.caret, mentions = MentionSuggestionsUiState.Closed)
            }
        DiscussionAction.DismissMentions -> copy(mentions = MentionSuggestionsUiState.Closed)
        is DiscussionAction.Attachment -> afterAttachment(action)
    }

internal fun DiscussionUiState.withComposerOpen(target: ComposerTarget, draft: String): DiscussionUiState {
    val marked = target is ComposerTarget.Reply && target.markedIn(threads)

    return copy(
        composerOpen = true,
        target = target,
        targetRecovered = false,
        spoiler = marked,
        spoilerFromTarget = marked,
        draft = draft,
        caret = draft.length,
        sendError = null,
        mentions = MentionSuggestionsUiState.Closed,
        attachedGif = null,
    )
}

internal fun ComposerTarget.Reply.markedIn(threads: List<ThreadComment>): Boolean {
    val root = threads.firstOrNull { it.id == rootId } ?: return false

    return (!root.deleted && root.spoiler) || root.replies.any { it.id == toCommentId && it.spoiler }
}

internal fun DiscussionUiState.resumesDraft(action: DiscussionAction.Composer): Boolean = when (action) {
    DiscussionAction.OpenComposer -> hasDraft
    DiscussionAction.StartNewThread -> target == ComposerTarget.NewThread && hasDraft
    is DiscussionAction.StartReply ->
        target == ComposerTarget.Reply(action.rootId, action.toPseudo, action.toCommentId) && hasDraft
    else -> false
}

private val DiscussionUiState.spoilerChosen: Boolean get() = spoiler != spoilerFromTarget

private val DiscussionUiState.hasDraft: Boolean
    get() = spoilerChosen || draft.isNotBlank() || attachedGif != null

internal val DiscussionUiState.nothingTyped: Boolean
    get() = !hasDraft || (!spoilerChosen && attachedGif == null &&
        (target as? ComposerTarget.Reply)?.toPseudo?.let { draft.trim() == "@$it" } == true)

internal fun DiscussionUiState.withComposerClosed(): DiscussionUiState {
    val closed = copy(
        composerOpen = false,
        sendError = null,
        mentions = MentionSuggestionsUiState.Closed,
        gifPickerOpen = false,
    )

    return if (target is ComposerTarget.Edit || nothingTyped) closed.withDraftCleared() else closed
}

internal fun DiscussionUiState.withDraftCleared() =
    copy(target = ComposerTarget.NewThread, targetRecovered = false, spoiler = false, spoilerFromTarget = false,
        draft = "", caret = 0, attachedGif = null)

private fun DiscussionUiState.afterAttachment(action: DiscussionAction.Attachment) = when (action) {
    DiscussionAction.OpenGifPicker -> copy(gifPickerOpen = true)
    DiscussionAction.CloseGifPicker -> copy(gifPickerOpen = false)
    is DiscussionAction.AttachGif -> copy(attachedGif = action.gif, gifPickerOpen = false)
    DiscussionAction.RemoveGif -> copy(attachedGif = null)
}

internal fun DiscussionUiState.resolvingReply(): DiscussionUiState {
    val to = reply ?: return this
    val root = threads.firstOrNull { it.containsComment(to.toCommentId) }
    val author = threads.message(to.toCommentId)?.author

    return if (root == null) this
        else copy(target = to.copy(rootId = root.id, toPseudo = author?.pseudo)).unfoldingSent()
}
