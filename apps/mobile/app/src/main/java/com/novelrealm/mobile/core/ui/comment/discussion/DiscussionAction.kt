package com.novelrealm.mobile.core.ui.comment.discussion

import com.novelrealm.client.model.GifResponse
import com.novelrealm.client.model.MentionSuggestionResponse
import com.novelrealm.mobile.core.ui.comment.thread.ThreadComment
import com.novelrealm.mobile.core.ui.gifpicker.picker.GifPickerAction

sealed interface DiscussionAction {
    sealed interface Notice : DiscussionAction

    sealed interface Feedback : DiscussionAction

    data class Picker(val action: GifPickerAction) : DiscussionAction

    data class Order(val order: CommentOrder) : DiscussionAction

    data class ShowReplies(val rootId: Long, val count: Int) : Notice

    data class Reactors(val commentId: Long?) : Feedback

    data object Retry : DiscussionAction

    data object LoadMore : DiscussionAction

    data object LoadPrevious : DiscussionAction

    data class FinishRemoval(val noticeId: String, val undo: Boolean) : Feedback

    data object ActionErrorShown : Notice

    data object ShowArrivals : Notice

    data object Send : DiscussionAction

    data class Delete(val id: Long) : Feedback

    data class React(val commentId: Long, val emoji: String) : Feedback

    data class Vote(val commentId: Long, val value: Int, val active: Boolean) : Feedback

    data class OpenUser(val userId: Long) : DiscussionAction

    data class ToggleGifFavorite(val gif: GifResponse) : DiscussionAction

    data class Seen(val commentId: Long) : Feedback

    data object HighlightShown : Notice

    data class Reveal(val commentId: Long) : DiscussionAction

    sealed interface Composer : DiscussionAction

    data object StartNewThread : Composer

    data class StartReply(
        val rootId: Long,
        val toUserId: Long?,
        val toPseudo: String?,
        val mention: Boolean,
        val toCommentId: Long = rootId,
    ) : Composer

    data class StartEdit(val comment: ThreadComment, val rootId: Long?) : Composer

    data class ChangeDraft(val draft: String, val caret: Int = draft.length) : DraftChange

    data object ToggleSpoiler : DraftChange

    data object OpenComposer : Composer

    data object CloseComposer : Composer

    data object CancelComposer : Composer

    data class PickMention(val user: MentionSuggestionResponse) : DraftChange

    data object DismissMentions : DraftChange

    sealed interface DraftChange : Composer

    sealed interface Attachment : DraftChange

    data object OpenGifPicker : Attachment

    data object CloseGifPicker : Attachment

    data class AttachGif(val gif: GifResponse) : Attachment

    data object RemoveGif : Attachment
}

/** The pseudo a reply opens its draft on, when it aims at someone to mention. */
internal val DiscussionAction.StartReply.mentionedPseudo: String?
    get() = toPseudo?.takeIf { mention && it.isNotBlank() }

internal fun ThreadComment.replyIn(rootId: Long): DiscussionAction.StartReply {
    val mention = mentionedOnReply(root = id == rootId) != null

    return DiscussionAction.StartReply(rootId, author.userId, author.pseudo, mention, id)
}
