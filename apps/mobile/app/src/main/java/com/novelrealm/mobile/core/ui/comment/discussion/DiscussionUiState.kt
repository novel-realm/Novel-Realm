package com.novelrealm.mobile.core.ui.comment.discussion

import com.novelrealm.client.model.GifResponse
import com.novelrealm.client.model.Target as ReportKind
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.comment.reaction.ReactorsDetails
import com.novelrealm.mobile.core.ui.comment.thread.ReplyPaging
import com.novelrealm.mobile.core.ui.comment.thread.ThreadComment
import com.novelrealm.mobile.core.ui.comment.thread.containsComment
import com.novelrealm.mobile.core.ui.gif.GifFavoriteSet
import com.novelrealm.mobile.core.ui.gifpicker.picker.GifPickerUiState
import com.novelrealm.mobile.core.ui.mentionpicker.MentionSuggestionsUiState
import com.novelrealm.mobile.core.ui.noticequeue.PendingCommit

internal const val MAX_COMMENT_LENGTH = 2_000

enum class CommentOrder { Newest, Discussed, Oldest }

data class CommentInput(
    val limit: Int,
    val replyFallback: Int = R.string.reader_comment_reply_thread_label,
)

data class DiscussionUiState(
    val kind: ReportKind = ReportKind.CHAPTER_COMMENT,
    val input: CommentInput? = CommentInput(MAX_COMMENT_LENGTH),
    val orders: List<CommentOrder> = listOf(CommentOrder.Newest),
    val order: CommentOrder = orders.first(),
    val replyCounts: Map<Long, Int> = emptyMap(),
    val reactorsId: Long? = null,
    val reactors: ReactorsDetails = ReactorsDetails(),
    val spoiler: Boolean = false,
    /** The mark a reply to hidden words starts with, which is not yet something the member wrote. */
    val spoilerFromTarget: Boolean = false,
    val isLoading: Boolean = true,
    val error: UiText? = null,
    val threads: List<ThreadComment> = emptyList(),
    val total: Long = 0,
    val firstPage: Int = 0,
    val isLoadingMore: Boolean = false,
    val endReached: Boolean = false,
    val composerOpen: Boolean = false,
    val draft: String = "",
    val caret: Int = draft.length,
    val arrivals: Set<Long> = emptySet(),
    val removals: List<PendingCommit<Long>> = emptyList(),
    val target: ComposerTarget = ComposerTarget.NewThread,
    /** A restored recipient can be on a page that has yet to load. */
    val targetRecovered: Boolean = false,
    val isSending: Boolean = false,
    val actionError: UiText? = null,
    val sendError: UiText? = null,
    val mentions: MentionSuggestionsUiState = MentionSuggestionsUiState.Closed,
    val picker: GifPickerUiState = GifPickerUiState(),
    val gifAvailable: Boolean = false,
    val gifPickerOpen: Boolean = false,
    val attachedGif: GifResponse? = null,
    val gifFavorites: GifFavoriteSet = GifFavoriteSet(),
    val highlightedCommentId: Long? = null,
    val missingCommentId: Long? = null,
    val myUserId: Long? = null,
    val myAvatarUrl: String? = null,
    val myPseudo: String? = null,
) {
    internal val reading: Boolean get() = isLoading || isLoadingMore

    internal val reply: ComposerTarget.Reply? get() = target as? ComposerTarget.Reply

    internal val replyName: String? get() = reply?.toPseudo?.takeUnless { targetDeleted }

    val canSend: Boolean
        get() = input != null && draft.length <= input.limit && !isSending && !targetDeleted && !awaitingTarget &&
            (draft.isNotBlank() || canSendGif)

    private val awaitingTarget: Boolean
        get() = target is ComposerTarget.Reply && targetRecovered && (isLoading || error != null)

    private val canSendGif: Boolean
        get() = if (target is ComposerTarget.Edit) target.comment.gif != null else attachedGif != null

    internal val addressedId: Long?
        get() = when (val current = target) {
            is ComposerTarget.Reply -> current.toCommentId
            is ComposerTarget.Edit -> current.comment.id
            ComposerTarget.NewThread -> null
        }

    internal val targetDeleted: Boolean
        get() {
            val id = addressedId ?: return false

            val absent = !holds(id) && (endReached || !targetRecovered) && !awaitingTarget

            return absent || threads.message(id)?.deleted == true || removals.any { it.key == id }
        }

    val canAttachGif: Boolean
        get() = gifAvailable && attachedGif == null && target !is ComposerTarget.Edit

    fun holds(commentId: Long): Boolean = threads.any { it.containsComment(commentId) }

    internal val commentMissing: Boolean
        get() = missingCommentId != null && !holds(missingCommentId)

    internal fun withPendingRemovals(): DiscussionUiState = removals.fold(this) { current, removal ->
        current.withDeleted(removal.key)
    }
}

internal fun DiscussionUiState.withPublished(
    created: ThreadComment,
    rootId: Long?,
): DiscussionUiState {
    val sent = withComposerClosed().withDraftCleared().copy(isSending = false)

    if (holds(created.id)) return sent.highlighting(created.id)

    return sent.copy(threads = threads.withCreated(created, rootId, order), total = total + 1).highlighting(created.id)
}

internal fun DiscussionUiState.withEdited(updated: ThreadComment, rootId: Long?) =
    withComposerClosed().withDraftCleared().copy(
        isSending = false,
        threads = threads.withReplaced(updated, rootId),
    ).highlighting(updated.id)

/** A live update may already have applied this deletion while the request was in flight. */
internal fun DiscussionUiState.withDeleted(commentId: Long): DiscussionUiState {
    if (!holds(commentId)) return this

    return copy(threads = threads.withoutComment(commentId).ranked(order), total = (total - 1).coerceAtLeast(0),
        highlightedCommentId = highlightedCommentId?.takeUnless { it == commentId }, arrivals = arrivals - commentId)
}

internal fun DiscussionUiState.seen(action: DiscussionAction.Notice): DiscussionUiState = when (action) {
    is DiscussionAction.ShowReplies -> copy(replyCounts = replyCounts + (action.rootId to action.count))
    DiscussionAction.ActionErrorShown -> copy(actionError = null)
    DiscussionAction.HighlightShown -> copy(highlightedCommentId = null)
    DiscussionAction.ShowArrivals -> copy(arrivals = emptySet()).highlighting(arrivals.firstOrNull())
}

/**
 * Points at the message [id] and unfolds the replies down to it. The root of a thread unfolds their first page, as the
 * reader opened on it reads its answers.
 */
internal fun DiscussionUiState.highlighting(id: Long?): DiscussionUiState {
    val marked = copy(highlightedCommentId = id)
    val root = threads.firstOrNull { id != null && it.containsComment(id) } ?: return marked
    val replies = root.replies.filterNot { it.id in arrivals }
    val shown = replyCounts[root.id] ?: 0

    return marked.unfolding(root.id, when {
        id != root.id -> replies.indexOfFirst { it.id == id } + 1
        shown == 0 -> ReplyPaging(replies.size, shown).next()
        else -> shown
    })
}

/** The reply being sent joins the end of its thread, unfolded so that it shows from the moment it leaves. */
internal fun DiscussionUiState.unfoldingSent(): DiscussionUiState {
    val root = threads.firstOrNull { it.id == reply?.rootId }

    return if (!isSending || root == null) this else unfolding(root.id, root.replies.size + 1)
}

/** A thread the member unfolded further stays so. */
private fun DiscussionUiState.unfolding(rootId: Long, count: Int): DiscussionUiState =
    if (count <= (replyCounts[rootId] ?: 0)) this else copy(replyCounts = replyCounts + (rootId to count))
