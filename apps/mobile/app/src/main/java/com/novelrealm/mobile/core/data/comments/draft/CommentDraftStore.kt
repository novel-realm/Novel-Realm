package com.novelrealm.mobile.core.data.comments.draft

import com.novelrealm.mobile.core.data.comments.discussion.DiscussionHost
import com.novelrealm.mobile.core.data.submission.DraftRecovery
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.comment.discussion.ComposerTarget
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionUiState
import com.novelrealm.mobile.core.ui.comment.discussion.nothingTyped
import com.novelrealm.mobile.core.ui.comment.discussion.resolvingReply
import com.novelrealm.mobile.core.ui.comment.discussion.withComposerClosed
import com.novelrealm.mobile.core.ui.comment.discussion.withDraftCleared
import com.novelrealm.mobile.core.ui.mentionpicker.MentionAutocomplete

internal class CommentDraftStore<R : Any>(
    host: DiscussionHost,
    private val mentions: MentionAutocomplete<*>,
    private val recovery: DraftRecovery<CommentDraft, R>,
) {
    private val current = host.current
    private val update = host.update
    private val drafts = TargetDrafts<String>()
    private val answered = mutableMapOf<String, ComposerTarget.Reply>()
    private var field = CommentField()

    fun open(next: CommentField, sending: Boolean) {
        recovery.stopReading()

        if (field.name != next.name) {
            val before = current()
            keep(before, before.written(mentions.pickedMentions))

            val reply = before.target as? ComposerTarget.Reply

            if (reply != null && !before.nothingTyped) answered[field.name] = reply

            mentions.forget()
            field = next

            val target = answered.remove(field.name) ?: ComposerTarget.NewThread
            update { it.withComposerClosed().withDraftCleared().copy(target = target) }
            takeUp()

            if (current().nothingTyped) update { it.copy(target = ComposerTarget.NewThread) }
        }

        field = next
        update { it.copy(input = next.input, isSending = sending, targetRecovered = it.target is ComposerTarget.Reply) }
    }

    fun owns(other: CommentField) = field.name == other.name

    fun keep(before: DiscussionUiState, written: WrittenComment) {
        if (before.target !is ComposerTarget.Edit && !before.nothingTyped) {
            drafts.keep(field.slot(before.target), written)
        }
    }

    fun takeUp() {
        val target = current().target
        val slot = field.slot(target)
        val kept = drafts.resume(slot)?.takeUnless { recovery.clearedElsewhere(slot) }

        if (kept != null || target == ComposerTarget.NewThread) mentions.restore(kept?.mentions.orEmpty())

        if (kept == null) return

        update {
            it.copy(draft = kept.text, caret = kept.caret, attachedGif = kept.gif, spoiler = kept.spoiler,
                sendError = kept.error, composerOpen = it.composerOpen || kept.error != null)
        }
    }

    fun slot(target: ComposerTarget) = field.slot(target)

    fun resumeSaved() {
        val target = current().target
        val slot = field.slot(target)

        recovery.lastWritten.set(field.name, slot.takeIf { target is ComposerTarget.Reply })
        recovery.resume(slot) { saved ->
            restore(saved)

            if (target is ComposerTarget.Reply && saved.answers != target) {
                recovery.keep(slot, saved.copy(answers = target, reply = null))
            }
        }
    }

    fun resumeLast() = recovery.resumeLast(field.name) { slot, saved ->
        val reply = saved.reply
        val target = saved.answers ?: reply?.let { ComposerTarget.Reply(it.id, it.pseudo) } ?: ComposerTarget.NewThread
        val destination = field.slot(target)

        // Version 1.11 kept passage replies in the paragraph slot, and chapter replies without their recipient.
        if (reply != null && slot == field.name && target is ComposerTarget.Reply) {
            recovery.keep(destination, saved.copy(answers = target, reply = null), movedFrom = slot)
            recovery.lastWritten.set(field.name, destination)
        } else if (destination != slot) return@resumeLast

        update { it.copy(target = target, targetRecovered = true).resolvingReply() }
        restore(saved)
    }

    private fun restore(saved: CommentDraft) {
        mentions.restore(saved.mentions)
        update { it.withRecovered(saved) }
    }

    fun lostElsewhere(): Boolean {
        val slot = field.slot(current().target)

        if (recovery.clearedElsewhere(slot)) return true

        recovery.resume(slot) {
            if (it.differsFrom(current().toCommentDraft(mentions.pickedMentions))) restore(it)
        }

        return false
    }

    fun posted(sent: CommentField, slot: String) {
        drafts.resume(slot)
        answered.remove(sent.name)
    }

    fun failed(slot: String, error: UiText) = drafts.fail(slot, error)
}
