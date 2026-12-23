package com.novelrealm.mobile.feature.reader.comment.discussion

import com.novelrealm.client.model.ChapterCommentResponse
import com.novelrealm.client.model.GifResponse
import com.novelrealm.client.model.MentionSuggestionResponse

sealed interface ChapterCommentsAction {
    data object Retry : ChapterCommentsAction

    /** Loads the next threads, on a button rather than on scroll: nobody wants a page end that grows by itself. */
    data object LoadMore : ChapterCommentsAction

    data class FinishRemoval(val noticeId: String, val undo: Boolean) : ChapterCommentsAction

    data object ActionErrorShown : ChapterCommentsAction

    data object ShowArrivals : ChapterCommentsAction

    data object Send : ChapterCommentsAction

    /** The root id is null when the message is itself a root. */
    data class Delete(val comment: ChapterCommentResponse, val rootId: Long?) : ChapterCommentsAction

    /** Sets or removes an emoji; the server decides which, and its answer is applied as it comes, without guessing. */
    data class React(val commentId: Long, val emoji: String) : ChapterCommentsAction

    /** Sets, switches or removes a vote; the server decides which, and its answer is applied as it comes. */
    data class Vote(val commentId: Long, val value: Int) : ChapterCommentsAction

    data class OpenUser(val userId: Long) : ChapterCommentsAction

    /** Adds the GIF of a message to the reader's favourites, or takes it out; a refusal undoes it. */
    data class ToggleGifFavorite(val gif: GifResponse) : ChapterCommentsAction

    data class Seen(val commentId: Long) : ChapterCommentsAction

    data object HighlightShown : ChapterCommentsAction

    /** Shows the thread of [commentId], seeing more until it is loaded, and highlights the message; once a chapter. */
    data class Reveal(val commentId: Long) : ChapterCommentsAction

    /** What the composer does with its draft: none of it reaches the server before [Send]. */
    sealed interface Composer : ChapterCommentsAction

    data object StartNewThread : Composer

    /** Mention the author of a nested reply so they receive a notification along with the thread author. */
    data class StartReply(
        val rootId: Long,
        val toUserId: Long?,
        val toPseudo: String?,
        val mention: Boolean,
        val toCommentId: Long = rootId,
    ) : Composer

    data class StartEdit(val comment: ChapterCommentResponse, val rootId: Long?) : Composer

    data class ChangeDraft(val draft: String, val caret: Int = draft.length) : Composer

    data object CloseComposer : Composer

    /** « Annuler » over the field: closes it, and gives up the edit whose words a mere closing keeps. */
    data object CancelComposer : Composer

    /** Puts the chosen pseudo in place of the `@` being typed, and remembers whom it designates. */
    data class PickMention(val user: MentionSuggestionResponse) : Composer

    data object DismissMentions : Composer

    sealed interface Attachment : Composer

    data object OpenGifPicker : Attachment

    data object CloseGifPicker : Attachment

    data class AttachGif(val gif: GifResponse) : Attachment

    data object RemoveGif : Attachment
}

/** The pseudo a reply opens its draft on, when it aims at someone to mention. */
internal val ChapterCommentsAction.StartReply.mentionedPseudo: String?
    get() = toPseudo?.takeIf { mention && it.isNotBlank() }
