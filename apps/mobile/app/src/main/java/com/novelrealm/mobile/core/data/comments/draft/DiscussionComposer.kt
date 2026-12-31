package com.novelrealm.mobile.core.data.comments.draft

import com.novelrealm.mobile.core.data.comments.discussion.CommentMessage
import com.novelrealm.mobile.core.data.comments.discussion.DiscussionHost
import com.novelrealm.mobile.core.data.submission.DraftRecovery
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.comment.discussion.ComposerTarget
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionAction
import com.novelrealm.mobile.core.ui.comment.discussion.afterComposer
import com.novelrealm.mobile.core.ui.comment.discussion.mentionedPseudo
import com.novelrealm.mobile.core.ui.comment.discussion.message
import com.novelrealm.mobile.core.ui.comment.discussion.nothingTyped
import com.novelrealm.mobile.core.ui.comment.discussion.resumesDraft
import com.novelrealm.mobile.core.ui.comment.discussion.unfoldingSent
import com.novelrealm.mobile.core.ui.comment.discussion.withComposerClosed
import com.novelrealm.mobile.core.ui.comment.discussion.withDraftCleared
import com.novelrealm.mobile.core.ui.mentionpicker.MentionAutocomplete
import com.novelrealm.mobile.core.ui.mentionpicker.MentionSuggestionsUiState

internal class DiscussionComposer<R : Any>(
    host: DiscussionHost,
    private val mentions: MentionAutocomplete<*>,
    private val recovery: DraftRecovery<CommentDraft, R>,
    private val refreshGifs: () -> Unit,
) {
    private val current = host.current
    private val update = host.update
    private val store = CommentDraftStore(host, mentions, recovery)

    fun open(field: CommentField, sending: Boolean) {
        store.open(field, sending)

        if (field.input == null || sending) return

        if (current().nothingTyped) store.resumeLast() else catchUp()
    }

    fun close() {
        if (current().target is ComposerTarget.Reply && current().nothingTyped) edit(DiscussionAction.CancelComposer)

        recovery.stopReading()
        mentions.cancelSearch()
        update { it.withComposerClosed() }
    }

    fun catchUp() {
        val now = current()

        val writing = now.input != null && !now.nothingTyped

        if (now.isSending || !writing || now.target is ComposerTarget.Edit) return

        if (store.lostElsewhere()) {
            update { it.withComposerClosed().withDraftCleared() }
            published()
        }
    }

    fun edit(action: DiscussionAction.Composer) {
        val before = current()

        val refused = action is DiscussionAction.StartEdit &&
            before.threads.message(action.comment.id)?.mine != true

        if (before.isSending || before.input == null || refused) return

        val written = before.written(mentions.pickedMentions)

        if (!before.resumesDraft(action)) mentions.follow(action)

        if (action == DiscussionAction.DismissMentions) mentions.dismiss(before.draft, before.caret)

        if (action.opensComposer && !before.gifAvailable) refreshGifs()

        update { it.afterComposer(action) }

        if (current().target != before.target) {
            store.keep(before, written)
            store.takeUp()
        }

        save(action, before.target)

        if (action is DiscussionAction.ChangeDraft) mentions.suggest(action.draft, action.caret)
    }

    private fun save(action: DiscussionAction.Composer, before: ComposerTarget) {
        val now = current()

        if (action == DiscussionAction.CancelComposer && before is ComposerTarget.Edit) {
            recovery.clear(store.slot(before))
        }

        when {
            now.target != before || action.opensComposer || action is DiscussionAction.StartEdit -> store.resumeSaved()
            action.closesComposer -> recovery.stopReading()
            !action.changesDraft -> Unit
            now.nothingTyped || now.target.reads(now.draft, now.spoiler) -> recovery.clear(store.slot(now.target))
            else -> recovery.keep(store.slot(now.target), now.toCommentDraft(mentions.pickedMentions))
        }
    }

    fun prepareSend(): CommentMessage {
        recovery.stopReading()
        mentions.cancelSearch()

        val now = current()
        val body = now.draft.trim()
        update {
            it.copy(isSending = true, sendError = null, highlightedCommentId = null,
                mentions = MentionSuggestionsUiState.Closed).unfoldingSent()
        }

        return CommentMessage(body, mentions.mentionedUserIds(body), now.attachedGif, now.spoiler)
    }

    fun posted(field: CommentField, slot: String, visible: Boolean) {
        store.posted(field, slot)

        if (visible || !store.owns(field)) return

        update { it.withDraftCleared().copy(isSending = false) }
        mentions.forget()
        store.takeUp()
    }

    fun failed(field: CommentField, slot: String, error: UiText) {
        if (store.owns(field)) update { it.copy(isSending = false, composerOpen = true, sendError = error) }
        else store.failed(slot, error)
    }

    fun published() {
        mentions.forget()
        store.takeUp()
        store.resumeSaved()
    }
}

private val DiscussionAction.Composer.opensComposer: Boolean
    get() = this is DiscussionAction.StartNewThread || this is DiscussionAction.StartReply ||
        this == DiscussionAction.OpenComposer

private val DiscussionAction.Composer.closesComposer: Boolean
    get() = this == DiscussionAction.CloseComposer || this == DiscussionAction.CancelComposer

private val DiscussionAction.Composer.changesDraft: Boolean
    get() = this is DiscussionAction.ChangeDraft || this is DiscussionAction.PickMention ||
        this is DiscussionAction.AttachGif || this == DiscussionAction.RemoveGif ||
        this == DiscussionAction.ToggleSpoiler

private fun MentionAutocomplete<*>.follow(action: DiscussionAction.Composer) {
    when (action) {
        DiscussionAction.OpenComposer, DiscussionAction.StartNewThread, is DiscussionAction.StartEdit -> forget()
        is DiscussionAction.StartReply -> {
            forget()

            val pseudo = action.mentionedPseudo

            if (pseudo != null && action.toUserId != null) remember(action.toUserId, pseudo)
        }
        DiscussionAction.CloseComposer, DiscussionAction.CancelComposer -> cancelSearch()
        is DiscussionAction.PickMention -> {
            remember(action.user.id, action.user.pseudo)
            cancelSearch()
        }
        else -> Unit
    }
}
