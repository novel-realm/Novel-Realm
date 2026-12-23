package com.novelrealm.mobile.feature.reader.comment.composer

import com.novelrealm.client.model.CreateChapterCommentRequest
import com.novelrealm.mobile.core.data.account.MentionPlace
import com.novelrealm.mobile.core.data.submission.DraftRecovery
import com.novelrealm.mobile.core.ui.mentionpicker.MentionAutocomplete
import com.novelrealm.mobile.core.ui.mentionpicker.MentionSuggestionsUiState
import com.novelrealm.mobile.feature.reader.comment.discussion.ChapterCommentsAction
import com.novelrealm.mobile.feature.reader.comment.discussion.ChapterCommentsUiState
import com.novelrealm.mobile.feature.reader.comment.discussion.ComposerTarget
import com.novelrealm.mobile.feature.reader.comment.discussion.afterComposer
import com.novelrealm.mobile.feature.reader.comment.discussion.mentionedPseudo
import com.novelrealm.mobile.feature.reader.comment.discussion.nothingTyped
import com.novelrealm.mobile.feature.reader.comment.discussion.resumesDraft
import com.novelrealm.mobile.feature.reader.comment.discussion.withComposerClosed
import com.novelrealm.mobile.feature.reader.comment.discussion.withDraftCleared
import kotlinx.coroutines.flow.StateFlow

/** The composer of a chapter: one field, where each comment waits for its turn under the target it goes to. */
internal class ChapterCommentComposer(private val state: StateFlow<ChapterCommentsUiState>,
    private val mentions: MentionAutocomplete<MentionPlace>,
    private val recovery: DraftRecovery<CommentDraft, CreateChapterCommentRequest>,
    private val refreshGifs: () -> Unit,
    private val update: ((ChapterCommentsUiState) -> ChapterCommentsUiState) -> Unit) {
    private val drafts = TargetDrafts<ComposerTarget>()

    /** Puts back in the field what was being written when the chapter was left. */
    fun recover() = recovery.resumeLast(CHAPTER_FIELD) { slot, draft ->
        val target = draft.answers ?: ComposerTarget.NewThread

        // Version 1.11.0 saved a reply without its person: it waits under the comment it answers.
        if (slot == target.slot) {
            update { it.copy(target = target, targetRecovered = true) }
            restore(draft)
        }
    }

    fun edit(action: ChapterCommentsAction.Composer) {
        val before = state.value

        if (before.isSending) return

        val written = before.written(mentions.pickedMentions)

        if (!before.resumesDraft(action)) mentions.follow(action)

        if (action == ChapterCommentsAction.DismissMentions) mentions.dismiss(before.draft, before.caret)

        if (action.opensComposer && !before.gifAvailable) refreshGifs()

        update { it.afterComposer(action) }

        if (state.value.target != before.target) {
            if (before.target !is ComposerTarget.Edit && !before.nothingTyped) drafts.keep(before.target, written)

            takeUpAside()
        }

        save(action, before.target)

        if (action is ChapterCommentsAction.ChangeDraft) mentions.suggest(action.draft, action.caret)
    }

    private fun takeUpAside() {
        val target = state.value.target
        val kept = drafts.resume(target)?.takeUnless { recovery.clearedElsewhere(target.slot) }

        if (kept != null || target == ComposerTarget.NewThread) mentions.restore(kept?.mentions.orEmpty())

        if (kept != null) update { it.copy(draft = kept.text, caret = kept.caret, attachedGif = kept.gif) }
    }

    private fun save(action: ChapterCommentsAction.Composer, before: ComposerTarget) {
        val now = state.value

        if (action == ChapterCommentsAction.CancelComposer && before is ComposerTarget.Edit) recovery.clear(before.slot)

        when {
            now.target != before || action.opensComposer || action is ChapterCommentsAction.StartEdit -> resumeSaved()
            action.closesComposer -> recovery.stopReading()
            action.changesDraft && now.target.reads(now.draft) -> recovery.clear(now.target.slot)
            action.changesDraft -> recovery.keep(now.target.slot, now.toCommentDraft(mentions.pickedMentions))
        }
    }

    private fun resumeSaved() {
        val target = state.value.target

        recovery.lastWritten.set(CHAPTER_FIELD, target.slot.takeIf { target is ComposerTarget.Reply })
        recovery.resume(target.slot) { draft ->
            restore(draft)

            if (draft.answers != target && target is ComposerTarget.Reply) {
                recovery.keep(target.slot, draft.copy(answers = target))
            }
        }
    }

    private fun restore(draft: CommentDraft) {
        mentions.restore(draft.mentions)
        update { it.withRecovered(draft) }
    }

    /** Another screen may have sent the comment shown here, or gone on with it, while this one lay behind. */
    fun catchUp() {
        val now = state.value

        if (now.isSending || now.nothingTyped || now.target is ComposerTarget.Edit) return

        if (recovery.clearedElsewhere(now.target.slot)) {
            update { it.withComposerClosed().withDraftCleared() }
            published()
        } else {
            recovery.resume(now.target.slot) {
                if (it.differsFrom(state.value.toCommentDraft(mentions.pickedMentions))) restore(it)
            }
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

    /** The comment just sent leaves the field to the new one it had put aside, if any. */
    fun published() {
        takeUpAside()
        resumeSaved()
    }
}

private fun ChapterCommentsUiState.written(mentions: Map<Long, String>) =
    WrittenComment(draft, caret, attachedGif, mentions)

private val ChapterCommentsAction.Composer.opensComposer: Boolean
    get() = this is ChapterCommentsAction.StartNewThread || this is ChapterCommentsAction.StartReply

private val ChapterCommentsAction.Composer.closesComposer: Boolean
    get() = this == ChapterCommentsAction.CloseComposer || this == ChapterCommentsAction.CancelComposer

private val ChapterCommentsAction.Composer.changesDraft: Boolean
    get() = this is ChapterCommentsAction.ChangeDraft || this is ChapterCommentsAction.PickMention ||
        this is ChapterCommentsAction.AttachGif || this == ChapterCommentsAction.RemoveGif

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
