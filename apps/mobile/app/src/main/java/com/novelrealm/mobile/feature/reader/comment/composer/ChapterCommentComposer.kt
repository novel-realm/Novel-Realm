package com.novelrealm.mobile.feature.reader.comment.composer

import com.novelrealm.mobile.core.data.account.MentionPlace
import com.novelrealm.mobile.core.ui.mentionpicker.MentionAutocomplete
import com.novelrealm.mobile.core.ui.mentionpicker.MentionSuggestionsUiState
import com.novelrealm.mobile.feature.reader.comment.discussion.ChapterCommentsAction
import com.novelrealm.mobile.feature.reader.comment.discussion.ChapterCommentsUiState
import com.novelrealm.mobile.feature.reader.comment.discussion.afterComposer
import com.novelrealm.mobile.feature.reader.comment.discussion.mentionedPseudo
import com.novelrealm.mobile.feature.reader.comment.discussion.resumesDraft
import kotlinx.coroutines.flow.StateFlow

internal class ChapterCommentComposer(private val state: StateFlow<ChapterCommentsUiState>,
    private val mentions: MentionAutocomplete<MentionPlace>, private val refreshGifs: () -> Unit,
    private val update: ((ChapterCommentsUiState) -> ChapterCommentsUiState) -> Unit) {
    private val drafts = ChapterDrafts()

    fun edit(action: ChapterCommentsAction.Composer) {
        val current = state.value

        if (current.isSending) return

        val opening = action.opensComposer || action is ChapterCommentsAction.StartEdit
        val switching = opening && !current.resumesDraft(action)

        if (switching) drafts.keep(current, mentions.pickedMentions)

        if (!current.resumesDraft(action)) mentions.follow(action)

        if (action == ChapterCommentsAction.DismissMentions) mentions.dismiss(current.draft, current.caret)

        if (action.opensComposer && !state.value.gifAvailable) refreshGifs()

        update {
            val next = it.afterComposer(action)

            if (switching) drafts.resume(next, mentions::restore) else next
        }

        if (action is ChapterCommentsAction.ChangeDraft) {
            mentions.suggest(action.draft, action.caret)
        }
    }

    fun prepareSend() {
        mentions.cancelSearch()
        update {
            it.copy(isSending = true, sendError = null, highlightedCommentId = null,
                mentions = MentionSuggestionsUiState.Closed)
        }
    }

    fun mentionedUserIds(body: String) = mentions.mentionedUserIds(body)

    fun published() = mentions.forget()
}

private val ChapterCommentsAction.Composer.opensComposer: Boolean
    get() = this is ChapterCommentsAction.StartNewThread || this is ChapterCommentsAction.StartReply

private fun MentionAutocomplete<*>.follow(action: ChapterCommentsAction.Composer) {
    when (action) {
        ChapterCommentsAction.StartNewThread, is ChapterCommentsAction.StartEdit -> forget()
        is ChapterCommentsAction.StartReply -> {
            forget()

            val pseudo = action.mentionedPseudo

            if (pseudo != null && action.toUserId != null) remember(action.toUserId, pseudo)
        }
        ChapterCommentsAction.CloseComposer, ChapterCommentsAction.CancelComposer -> cancelSearch()
        is ChapterCommentsAction.PickMention -> {
            remember(action.user.id, action.user.pseudo)
            cancelSearch()
        }
        else -> Unit
    }
}
