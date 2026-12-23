package com.novelrealm.mobile.feature.reader.passage.composer

import com.novelrealm.client.model.CreatePassageCommentRequest
import com.novelrealm.client.model.PassageCommentResponse
import com.novelrealm.mobile.core.data.account.MentionPlace
import com.novelrealm.mobile.core.data.submission.DraftRecovery
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.mentionpicker.MentionAutocomplete
import com.novelrealm.mobile.feature.reader.comment.composer.CommentDraft
import com.novelrealm.mobile.feature.reader.comment.composer.TargetDrafts
import com.novelrealm.mobile.feature.reader.comment.composer.WrittenComment
import com.novelrealm.mobile.feature.reader.comment.composer.caretFrom
import com.novelrealm.mobile.feature.reader.comment.composer.differsFrom
import com.novelrealm.mobile.feature.reader.passage.social.PassageSocialUiState
import com.novelrealm.mobile.feature.reader.passage.social.currentReplyTarget
import com.novelrealm.mobile.feature.reader.passage.social.nothingTyped
import com.novelrealm.mobile.feature.reader.passage.social.toCommentDraft
import kotlinx.coroutines.flow.StateFlow

/** The paragraph at [block] as the text now holds it, [hash] included: the field where its comments are written. */
internal data class PassageField(val block: Int, val hash: String?) {
    val name: String get() = passageSlot(block, hash)
}

/** The slot of a comment on the paragraph, which names its field, or of the reply to the comment [reply] on it. */
internal fun passageSlot(block: Int, hash: String?, reply: Long? = null) =
    replySlot("passage-$block-${hash.orEmpty()}", reply)

private fun replySlot(field: String, reply: Long?) = if (reply == null) field else "$field-reply-$reply"

/** Where a comment on the paragraph at [block] goes: under the comment [reply], or on the paragraph itself. */
private data class PassageTarget(val block: Int, val reply: Long?)

/**
 * The comments being written on the passages, each kept under the target it goes to: in memory while the reader is
 * open, with its caret and its failure, and on the disk once it is left.
 */
internal class PassageDraftStore(private val state: StateFlow<PassageSocialUiState>,
    private val mentions: MentionAutocomplete<MentionPlace>,
    private val recovery: DraftRecovery<CommentDraft, CreatePassageCommentRequest>,
    private val update: ((PassageSocialUiState) -> PassageSocialUiState) -> Unit) {
    private val drafts = TargetDrafts<PassageTarget>()

    /** The comment the field of each paragraph was answering when another paragraph opened. */
    private val answered = mutableMapOf<Int, PassageCommentResponse>()

    fun putAside(before: PassageSocialUiState, block: Int) {
        if (before.nothingTyped) return

        drafts.keep(PassageTarget(block, before.replyTo?.id), WrittenComment(before.draft, before.caret,
            before.attachedGif, mentions.pickedMentions, before.spoiler, before.error))
    }

    fun leave(before: PassageSocialUiState, block: Int) {
        putAside(before, block)
        before.replyTo?.takeUnless { before.nothingTyped }?.let { answered[block] = it }
        mentions.forget()
    }

    fun comeBack(field: PassageField) {
        update { it.copy(replyTo = answered.remove(field.block)) }
        takeUp(field)

        if (state.value.nothingTyped) update { it.copy(replyTo = null) }
    }

    /** Shows what was put aside for the target now in [field], unless another screen sent or erased it since. */
    fun takeUp(field: PassageField) {
        val reply = state.value.replyTo?.id
        val kept = drafts.resume(PassageTarget(field.block, reply)) ?: return

        if (recovery.clearedElsewhere(replySlot(field.name, reply))) return

        mentions.restore(kept.mentions)
        update {
            it.copy(draft = kept.text, caret = kept.caret, attachedGif = kept.gif, spoiler = kept.spoiler,
                error = kept.error, editing = it.editing || kept.error != null)
        }
    }

    fun save(field: PassageField) = recovery.keep(replySlot(field.name, state.value.replyTo?.id),
        state.value.toCommentDraft(mentions.pickedMentions))

    fun resumeSaved(field: PassageField) {
        val slot = replySlot(field.name, state.value.replyTo?.id)

        recovery.lastWritten.set(field.name, slot.takeIf { it != field.name })
        recovery.resume(slot) { restore(field.name, slot, it) }
    }

    fun resumeLast(field: PassageField) = recovery.resumeLast(field.name) { slot, saved ->
        restore(field.name, slot, saved)
    }

    /** Whether another screen sent or erased the comment shown; it takes up here what that screen went on with. */
    fun lostElsewhere(field: PassageField): Boolean {
        val slot = replySlot(field.name, state.value.replyTo?.id)

        if (recovery.clearedElsewhere(slot)) return true

        recovery.resume(slot) {
            if (it.differsFrom(state.value.toCommentDraft(mentions.pickedMentions))) restore(field.name, slot, it)
        }

        return false
    }

    fun posted(request: CreatePassageCommentRequest) {
        drafts.resume(PassageTarget(request.blockIndex, request.parentId))
        answered.remove(request.blockIndex)
    }

    fun failed(request: CreatePassageCommentRequest, message: UiText) =
        drafts.fail(PassageTarget(request.blockIndex, request.parentId), message)

    /** Version 1.11.0 kept one draft a paragraph: a reply found there moves to the comment it answers. */
    private fun restore(field: String, slot: String, saved: CommentDraft) {
        val reply = saved.reply

        if (reply != null && slot == field) {
            recovery.keep(replySlot(field, reply.id), saved)
            recovery.lastWritten.set(field, replySlot(field, reply.id))
            recovery.clear(field)
        }

        mentions.restore(saved.mentions)
        update { opened ->
            val unread = opened.threadLoading || opened.threadLoadFailed

            opened.copy(draft = saved.text, caret = saved.caretFrom(opened.draft, opened.caret),
                spoiler = saved.spoiler,
                replyTo = if (unread) reply else reply?.let { opened.thread.currentReplyTarget(it) },
                attachedGif = saved.gif)
        }
    }
}
