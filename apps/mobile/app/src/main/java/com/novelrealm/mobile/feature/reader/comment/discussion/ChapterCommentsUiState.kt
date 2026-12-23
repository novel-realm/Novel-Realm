package com.novelrealm.mobile.feature.reader.comment.discussion

import com.novelrealm.client.model.ChapterCommentResponse
import com.novelrealm.client.model.GifResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.gif.GifFavoriteSet
import com.novelrealm.mobile.core.ui.mention.replaceMention
import com.novelrealm.mobile.core.ui.mentionpicker.MentionSuggestionsUiState
import com.novelrealm.mobile.core.ui.noticequeue.PendingCommit
import kotlinx.serialization.Serializable

/** What the composer is doing, one thing at a time: a message cannot be edited while another one is answered. */
sealed interface ComposerTarget {
    data object NewThread : ComposerTarget

    @Serializable
    data class Reply(val rootId: Long, val toPseudo: String?, val toCommentId: Long = rootId) : ComposerTarget

    data class Edit(val comment: ChapterCommentResponse, val rootId: Long?) : ComposerTarget
}

/** The title of a list of comments, the chapter's or a paragraph's, with its count once there is one. */
internal fun commentsTitle(count: Long): UiText = if (count > 0) {
    UiText.Plural(R.plurals.reader_comment_count_title, count.toInt())
} else {
    UiText.Resource(R.string.reader_passage_title)
}

data class ChapterCommentsUiState(
    val isLoading: Boolean = true,
    val error: UiText? = null,
    val threads: List<ChapterCommentResponse> = emptyList(),
    /** Every message of the chapter, replies included: the count of the heading. */
    val total: Long = 0,
    val isLoadingMore: Boolean = false,
    val endReached: Boolean = false,
    val composerOpen: Boolean = false,
    val draft: String = "",
    val caret: Int = draft.length,
    val arrivals: Set<Long> = emptySet(),
    val removals: List<PendingCommit<Long>> = emptyList(),
    val target: ComposerTarget = ComposerTarget.NewThread,
    /** Whether [target] comes from the disk: its comment may lie on a page of the discussion not read yet. */
    val targetRecovered: Boolean = false,
    val isSending: Boolean = false,
    /** The failure of an action on the list (deleting, reacting, voting, seeing more), said over the page. */
    val actionError: UiText? = null,
    /** The failure of sending, shown in the composer, which keeps the draft. */
    val sendError: UiText? = null,
    val mentions: MentionSuggestionsUiState = MentionSuggestionsUiState.Closed,
    val gifAvailable: Boolean = false,
    val gifPickerOpen: Boolean = false,
    /** The GIF attached to the draft, never in an edit: a GIF is not edited. */
    val attachedGif: GifResponse? = null,
    /** The reader's favourite GIFs, for the heart on each GIF of the messages. */
    val gifFavorites: GifFavoriteSet = GifFavoriteSet(),
    val highlightedCommentId: Long? = null,
    /** The comment the chapter was opened for, once the whole discussion was searched without it. */
    val missingCommentId: Long? = null,
    val myUserId: Long? = null,
    val myAvatarUrl: String? = null,
    val myPseudo: String? = null,
) {
    /** A GIF alone is enough to send, except in an edit, where only the text counts. */
    val canSend: Boolean
        get() = !isSending && !targetDeleted && (draft.isNotBlank() || canSendGif)

    private val canSendGif: Boolean
        get() = attachedGif != null && target !is ComposerTarget.Edit

    internal val targetDeleted: Boolean
        get() {
            val id = when (val current = target) {
                is ComposerTarget.Reply -> current.toCommentId
                is ComposerTarget.Edit -> current.comment.id
                ComposerTarget.NewThread -> return false
            }

            return (!holds(id) && (endReached || !targetRecovered)) || removals.any { it.key == id }
        }

    /** A GIF joins a new message only, one per message: an edit changes the text alone. */
    val canAttachGif: Boolean
        get() = gifAvailable && attachedGif == null && target !is ComposerTarget.Edit

    /** Whether the loaded threads hold the message [commentId], root or reply. */
    fun holds(commentId: Long): Boolean = threads.any { root ->
        (root.id == commentId && !root.deleted) || root.replies.any { it.id == commentId && !it.deleted }
    }

    /** Whether to say that the comment is missing: a discussion read again may hold it since, once a mute is lifted. */
    internal val commentMissing: Boolean
        get() = missingCommentId != null && !holds(missingCommentId)

    internal fun withPendingRemovals(): ChapterCommentsUiState = removals.fold(this) { current, removal ->
        val root = current.threads.firstOrNull { it.replies.any { reply -> reply.id == removal.key } }
        current.withDeleted(removal.key, root?.id)
    }
}

/** The state once the composer did [action] to its draft. */
internal fun ChapterCommentsUiState.afterComposer(action: ChapterCommentsAction.Composer): ChapterCommentsUiState {
    if (resumesDraft(action)) return copy(composerOpen = true)

    return when (action) {
        is ChapterCommentsAction.ChangeDraft -> copy(draft = action.draft, caret = action.caret, sendError = null)
        ChapterCommentsAction.StartNewThread -> withComposerOpen(ComposerTarget.NewThread, draft = "")
        is ChapterCommentsAction.StartReply -> withComposerOpen(
            target = ComposerTarget.Reply(action.rootId, action.toPseudo, action.toCommentId),
            draft = action.mentionedPseudo?.let { "@$it " }.orEmpty(),
        )
        is ChapterCommentsAction.StartEdit ->
            withComposerOpen(ComposerTarget.Edit(action.comment, action.rootId), action.comment.body.orEmpty())
        ChapterCommentsAction.CloseComposer -> withComposerClosed()
        ChapterCommentsAction.CancelComposer ->
            if (target == ComposerTarget.NewThread) withComposerClosed() else withComposerClosed().withDraftCleared()
        is ChapterCommentsAction.PickMention ->
            replaceMention(draft, caret, action.user.pseudo).let { edit ->
                copy(draft = edit.text, caret = edit.caret, mentions = MentionSuggestionsUiState.Closed)
            }
        ChapterCommentsAction.DismissMentions -> copy(mentions = MentionSuggestionsUiState.Closed)
        is ChapterCommentsAction.Attachment -> afterAttachment(action)
    }
}

/** The composer opened on [target] with [draft], clear of the previous attempt. */
internal fun ChapterCommentsUiState.withComposerOpen(target: ComposerTarget, draft: String) = copy(
    composerOpen = true,
    target = target,
    targetRecovered = false,
    draft = draft,
    caret = draft.length,
    sendError = null,
    mentions = MentionSuggestionsUiState.Closed,
    attachedGif = null,
)

internal fun ChapterCommentsUiState.resumesDraft(action: ChapterCommentsAction.Composer): Boolean = when (action) {
    ChapterCommentsAction.StartNewThread -> target == ComposerTarget.NewThread && hasDraft
    is ChapterCommentsAction.StartReply ->
        target == ComposerTarget.Reply(action.rootId, action.toPseudo, action.toCommentId) && hasDraft
    else -> false
}

private val ChapterCommentsUiState.hasDraft: Boolean
    get() = draft.isNotBlank() || attachedGif != null

/** Whether the draft holds only what the app wrote in it: nothing, or the mention a reply opens with. */
internal val ChapterCommentsUiState.nothingTyped: Boolean
    get() = !hasDraft || (attachedGif == null &&
        (target as? ComposerTarget.Reply)?.toPseudo?.let { draft.trim() == "@$it" } == true)

internal fun ChapterCommentsUiState.withComposerClosed(): ChapterCommentsUiState {
    val closed = copy(
        composerOpen = false,
        sendError = null,
        mentions = MentionSuggestionsUiState.Closed,
        gifPickerOpen = false,
    )

    return if (target is ComposerTarget.Edit || nothingTyped) closed.withDraftCleared() else closed
}

internal fun ChapterCommentsUiState.withDraftCleared() =
    copy(target = ComposerTarget.NewThread, targetRecovered = false, draft = "", caret = 0, attachedGif = null)

internal fun ChapterCommentsUiState.withPublished(
    created: ChapterCommentResponse,
    rootId: Long?,
): ChapterCommentsUiState {
    val sent = withComposerClosed().withDraftCleared().copy(isSending = false, highlightedCommentId = created.id)

    if (holds(created.id)) return sent

    return sent.copy(threads = threads.withCreated(created, rootId), total = total + 1)
}

internal fun ChapterCommentsUiState.withEdited(updated: ChapterCommentResponse, rootId: Long?) =
    withComposerClosed().withDraftCleared().copy(
        isSending = false,
        threads = threads.withReplaced(updated, rootId),
        highlightedCommentId = updated.id,
    )

/** A live update may already have applied this deletion while the request was in flight. */
internal fun ChapterCommentsUiState.withDeleted(commentId: Long, rootId: Long?): ChapterCommentsUiState {
    if (!holds(commentId)) return this

    return copy(threads = threads.withoutComment(commentId, rootId), total = (total - 1).coerceAtLeast(0),
        highlightedCommentId = highlightedCommentId?.takeUnless { it == commentId }, arrivals = arrivals - commentId)
}

private fun ChapterCommentsUiState.afterAttachment(action: ChapterCommentsAction.Attachment) = when (action) {
    ChapterCommentsAction.OpenGifPicker -> copy(gifPickerOpen = true)
    ChapterCommentsAction.CloseGifPicker -> copy(gifPickerOpen = false)
    is ChapterCommentsAction.AttachGif -> copy(attachedGif = action.gif, gifPickerOpen = false)
    ChapterCommentsAction.RemoveGif -> copy(attachedGif = null)
}

/**
 * What the reader saw is not shown again: a refusal read in its notice, or a highlight. The arrivals join the
 * discussion, and the first of them takes the highlight.
 */
internal fun ChapterCommentsUiState.seen(action: ChapterCommentsAction): ChapterCommentsUiState = when (action) {
    ChapterCommentsAction.ActionErrorShown -> copy(actionError = null)
    ChapterCommentsAction.HighlightShown -> copy(highlightedCommentId = null)
    ChapterCommentsAction.ShowArrivals -> copy(arrivals = emptySet(), highlightedCommentId = arrivals.firstOrNull())
    else -> this
}
