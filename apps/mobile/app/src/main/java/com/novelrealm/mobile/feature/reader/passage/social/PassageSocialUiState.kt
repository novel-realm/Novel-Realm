package com.novelrealm.mobile.feature.reader.passage.social

import com.novelrealm.client.model.BlockActivityResponse
import com.novelrealm.client.model.CommentVotesResponse
import com.novelrealm.client.model.GifResponse
import com.novelrealm.client.model.PassageActivityResponse
import com.novelrealm.client.model.PassageCommentResponse
import com.novelrealm.mobile.core.data.anchor.StoredAnchor
import com.novelrealm.mobile.core.data.passage.PassageRepository
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.comment.thread.toThreadComment
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.core.ui.discussion.heldArrivals
import com.novelrealm.mobile.core.ui.gif.GifFavoriteSet
import com.novelrealm.mobile.core.ui.mention.insertMentionTrigger
import com.novelrealm.mobile.core.ui.mention.replaceMention
import com.novelrealm.mobile.core.ui.mentionpicker.MentionSuggestionsUiState
import com.novelrealm.mobile.core.ui.noticequeue.PendingCommit
import com.novelrealm.mobile.feature.reader.passage.text.NO_BLOCK

internal const val MENTION_TRIGGER = "@"

/**
 * Passages gone from the text of the chapter, by their [anchors] as stored, whose comments show apart with what they
 * kept of the text, [excerpt], when one of them names it.
 */
data class MovedPassage(val anchors: List<StoredAnchor>, val excerpt: String? = null)

data class PassageSocialUiState(
    /** Keyed by the index of the paragraph shown, where the anchors of the passages place their marks. */
    val activity: Map<Int, BlockActivityResponse> = emptyMap(),
    /** Comments whose passage left the chapter: they are reported at the end of the chapter. */
    val orphanedComments: Long = 0,
    /** The anchors of the commented passages gone from the text, whose thread the end of the chapter opens. */
    val orphans: List<StoredAnchor> = emptyList(),
    /**
     * The passages placed on each paragraph, as the server lists them: their comments make its thread, and the
     * reactions of the member on them are removed by their anchors.
     */
    val placed: Map<Int, List<PassageActivityResponse>> = emptyMap(),
    /** The paragraphs holding a passage edited since, or placed beside one of its neighbours only. */
    val changed: Set<Int> = emptySet(),
    /** The paragraph of the open thread, `NO_BLOCK` for the thread of the passage [moved] out of the text. */
    val threadBlock: Int? = null,
    val moved: MovedPassage? = null,
    /** The passage a link opened the thread for, whose comments the thread holds before the marks place it. */
    val landed: StoredAnchor? = null,
    val thread: List<PassageCommentResponse> = emptyList(),
    val threadLoading: Boolean = false,
    val threadLoadFailed: Boolean = false,
    val draft: String = "",
    val caret: Int = draft.length,
    val arrivals: Set<Long> = emptySet(),
    val removals: List<PendingCommit<Long>> = emptyList(),
    val spoiler: Boolean = false,
    val editing: Boolean = false,
    val isSending: Boolean = false,
    val replyTo: PassageCommentResponse? = null,
    /** The emoji whose rain plays once: the screen resets it, or every recomposition would replay the rain. */
    val celebration: String? = null,
    /** The error of an action in the thread sheet, which shows it: it never clears what is already shown. */
    val error: UiText? = null,
    /** The error of a reaction to a block, made on the page and shown there, the thread sheet being closed. */
    val reactionError: UiText? = null,
    val mentions: MentionSuggestionsUiState = MentionSuggestionsUiState.Closed,
    val gifAvailable: Boolean = false,
    val gifPickerOpen: Boolean = false,
    val attachedGif: GifResponse? = null,
    /** The reader's favourite GIFs, for the heart on each GIF of the thread. */
    val gifFavorites: GifFavoriteSet = GifFavoriteSet(),
    /** The signed-in reader shown at the head of the composer; `null` until `getMe()` answers. */
    val myUserId: Long? = null,
    val myAvatarUrl: String? = null,
    val myPseudo: String? = null,
    val draftBlock: Int? = null,
    val highlightedCommentId: Long? = null,
    /** The comment the thread was opened for, once the thread came back without it. */
    val missingCommentId: Long? = null,
) {
    /** Whether to say that the comment is missing: the thread read again may hold it since, once a mute is lifted. */
    internal val commentMissing: Boolean
        get() = missingCommentId != null && !thread.holds(missingCommentId)

    /** Whether the comment answered is gone: a reply back from the disk only knows it once the thread is read. */
    internal val answeredGone: Boolean
        get() = replyTo?.deleted == true && !threadLoading && !threadLoadFailed

    /** A passage gone from the text takes no comment: the server anchors a comment on a paragraph of the text. */
    val canSend: Boolean
        get() = !isSending && hasContent && moved == null && canReply

    private val canReply: Boolean
        get() = replyTo == null || (!replyTo.deleted && !threadLoading && !threadLoadFailed &&
            removals.none { it.key == replyTo.id })

    /**
     * The messages of the open thread, replies included, as the mark of its paragraph counts them, or as loaded for a
     * passage gone from the text, which has no mark.
     */
    val threadCommentCount: Long
        get() = if (moved != null) thread.sumOf { it.replies.size.toLong() } + thread.count { !it.deleted }
        else threadBlock?.let { activity[it]?.commentCount } ?: 0L

    /** Whether the passage of the open thread changed since some of its comments were written. */
    val threadChanged: Boolean
        get() = moved == null && threadBlock in changed

    private val hasContent: Boolean
        get() = (draft.isNotBlank() || attachedGif != null) && draft.length <= PassageRepository.MAX_BODY_LENGTH
}

/** The state once the composer did [action] to its draft. */
internal fun PassageSocialUiState.afterDraft(action: PassageSocialAction.Draft): PassageSocialUiState = when (action) {
    is PassageSocialAction.ChangeDraft -> copy(draft = action.draft, caret = action.caret)
    PassageSocialAction.InsertMentionTrigger -> insertMentionTrigger(draft, caret).let {
        copy(draft = it.text, caret = it.caret)
    }
    is PassageSocialAction.SetEditing -> withEditing(action.active)
    PassageSocialAction.ToggleSpoiler -> copy(spoiler = !spoiler)
    is PassageSocialAction.PickMention ->
        replaceMention(draft, caret, action.user.pseudo).let {
            copy(draft = it.text, caret = it.caret, mentions = MentionSuggestionsUiState.Closed)
        }
    PassageSocialAction.DismissMentions -> copy(mentions = MentionSuggestionsUiState.Closed)
    is PassageSocialAction.StartReply -> if (action.comment.id == replyTo?.id) copy(editing = true, error = null) else {
        val mention = mentionOf(action.comment)
        withDraftCleared().copy(editing = true, replyTo = action.comment, draft = mention, caret = mention.length,
            error = null)
    }
    PassageSocialAction.CancelReply -> withDraftCleared()
    is PassageSocialAction.Attachment -> afterAttachment(action)
}

internal fun PassageSocialUiState.withThreadOpened(blockIndex: Int, moved: MovedPassage?): PassageSocialUiState =
    (if (draftBlock == blockIndex) this else withDraftCleared()).copy(
        threadBlock = blockIndex,
        moved = moved,
        landed = null,
        draftBlock = blockIndex,
        thread = emptyList(),
        threadLoading = true,
        threadLoadFailed = false,
        arrivals = emptySet(),
        error = null,
        missingCommentId = null,
    )

internal fun PassageSocialUiState.withThreadClosed(): PassageSocialUiState = copy(
    threadBlock = null,
    moved = null,
    landed = null,
    editing = false,
    threadLoading = false,
    threadLoadFailed = false,
    arrivals = emptySet(),
    thread = emptyList(),
    mentions = MentionSuggestionsUiState.Closed,
    gifPickerOpen = false,
    highlightedCommentId = null,
    missingCommentId = null,
)

internal fun PassageSocialUiState.withCommentSent(blockIndex: Int, createdId: Long): PassageSocialUiState {
    val sent = withDraftCleared().copy(isSending = false, highlightedCommentId = createdId)

    if (thread.holds(createdId)) return sent

    return sent.copy(activity = activity.withCommentCountChange(blockIndex, change = 1))
}

internal fun PassageSocialUiState.voted(votes: CommentVotesResponse) = copy(thread = thread.withVotes(votes))

internal fun PassageSocialUiState.withPendingRemovals(): PassageSocialUiState {
    val block = threadBlock ?: return this

    return removals.fold(this) { current, removal -> current.withDeleted(block, removal.key) }
}

internal fun PassageSocialUiState.withDeleted(block: Int, id: Long): PassageSocialUiState {
    val open = threadBlock == block
    val remaining = if (open) thread.withoutPost(id) else thread

    if (open && remaining == thread) return this

    val updated = copy(thread = remaining, arrivals = arrivals - id,
        highlightedCommentId = highlightedCommentId?.takeUnless { it == id },
        replyTo = replyTo?.let { if (it.id == id) it.tombstone() else it })

    return if (block == NO_BLOCK) updated.copy(orphanedComments = (orphanedComments - 1).coerceAtLeast(0))
    else updated.copy(activity = activity.withCommentCountChange(block, change = -1))
}

internal fun PassageSocialUiState.withDraftCleared(): PassageSocialUiState = copy(
    draft = "",
    caret = 0,
    spoiler = false,
    editing = false,
    replyTo = null,
    mentions = MentionSuggestionsUiState.Closed,
    gifPickerOpen = false,
    attachedGif = null,
)

private fun PassageSocialUiState.afterAttachment(action: PassageSocialAction.Attachment) = when (action) {
    PassageSocialAction.OpenGifPicker -> copy(gifPickerOpen = true)
    PassageSocialAction.CloseGifPicker -> copy(gifPickerOpen = false)
    is PassageSocialAction.AttachGif -> copy(attachedGif = action.gif, gifPickerOpen = false)
    PassageSocialAction.RemoveGif -> copy(attachedGif = null)
}

internal fun PassageSocialUiState.afterNotice(action: PassageSocialAction.Notice) = when (action) {
    PassageSocialAction.ShowArrivals -> copy(arrivals = emptySet(), highlightedCommentId = arrivals.firstOrNull())
    PassageSocialAction.CelebrationShown -> copy(celebration = null)
    PassageSocialAction.ReactionErrorShown -> copy(reactionError = null)
    PassageSocialAction.HighlightShown -> copy(highlightedCommentId = null)
}

/**
 * The state once the thread of the open block came back, or failed. The first answer since it opened shows its failure,
 * whichever request brings it: a change of the passages may have asked again in the meantime.
 */
internal fun PassageSocialUiState.afterLoad(result: ApiResult<List<PassageCommentResponse>>): PassageSocialUiState =
    when (result) {
        is ApiResult.Success -> {
            val fresh = result.data
            val held = if (threadLoading) emptySet() else heldArrivals(
                thread.map { it.toThreadComment() }, fresh.map { it.toThreadComment() }, arrivals)
            copy(thread = fresh, threadLoading = false, threadLoadFailed = false, arrivals = held,
                missingCommentId = if (threadLoading) highlightedCommentId?.takeUnless { fresh.holds(it) }
                else missingCommentId,
                replyTo = replyTo?.let { target -> fresh.currentReplyTarget(target) })
        }
        is ApiResult.Error -> if (threadLoading) copy(threadLoading = false, threadLoadFailed = true,
            error = result.toUiText()) else this
    }
