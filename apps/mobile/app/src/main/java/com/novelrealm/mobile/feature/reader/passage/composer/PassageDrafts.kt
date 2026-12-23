package com.novelrealm.mobile.feature.reader.passage.composer

import com.novelrealm.client.model.CreatePassageCommentRequest
import com.novelrealm.client.model.PassageCommentResponse
import com.novelrealm.mobile.core.data.account.MentionPlace
import com.novelrealm.mobile.core.data.anchor.ChapterAnchors
import com.novelrealm.mobile.core.data.submission.DraftRecovery
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.core.ui.mentionpicker.MentionAutocomplete
import com.novelrealm.mobile.core.ui.mentionpicker.MentionSuggestionsUiState
import com.novelrealm.mobile.feature.reader.comment.composer.CommentDraft
import com.novelrealm.mobile.feature.reader.passage.social.MovedPassage
import com.novelrealm.mobile.feature.reader.passage.social.PassageSocialAction
import com.novelrealm.mobile.feature.reader.passage.social.PassageSocialUiState
import com.novelrealm.mobile.feature.reader.passage.social.afterDraft
import com.novelrealm.mobile.feature.reader.passage.social.afterPost
import com.novelrealm.mobile.feature.reader.passage.social.anchorOf
import com.novelrealm.mobile.feature.reader.passage.social.commentRequest
import com.novelrealm.mobile.feature.reader.passage.social.mentionedBy
import com.novelrealm.mobile.feature.reader.passage.social.nothingTyped
import com.novelrealm.mobile.feature.reader.passage.social.withThreadClosed
import com.novelrealm.mobile.feature.reader.passage.social.withThreadOpened
import kotlinx.coroutines.flow.StateFlow

/** The composer of the passages: one field a paragraph, where each comment waits under the target it goes to. */
internal class PassageDrafts(private val state: StateFlow<PassageSocialUiState>,
    private val mentions: MentionAutocomplete<MentionPlace>,
    private val update: ((PassageSocialUiState) -> PassageSocialUiState) -> Unit,
    private val recovery: DraftRecovery<CommentDraft, CreatePassageCommentRequest>,
    private val refreshGifs: () -> Unit) {
    private val store = PassageDraftStore(state, mentions, recovery, update)

    /** A passage gone from the text takes no comment: its thread shows no composer, and opens none. */
    fun edit(action: PassageSocialAction.Draft, anchors: ChapterAnchors?) {
        val before = state.value

        if (before.isSending || before.moved != null) return

        when (action) {
            is PassageSocialAction.PickMention -> {
                mentions.remember(action.user.id, action.user.pseudo)
                mentions.cancelSearch()
            }
            PassageSocialAction.DismissMentions -> mentions.dismiss(before.draft, before.caret)
            else -> Unit
        }

        update { it.afterDraft(action) }

        if (action.opensComposer && !before.gifAvailable) refreshGifs()

        before.threadBlock?.let { block ->
            val field = anchors.field(block)

            if (state.value.replyTo?.id != before.replyTo?.id) switch(before, field)
            else if (action.changesContent) store.save(field)
        }

        if (action is PassageSocialAction.ChangeDraft || action == PassageSocialAction.InsertMentionTrigger) {
            mentions.suggest(state.value.draft, state.value.caret)
        }
    }

    private fun switch(before: PassageSocialUiState, field: PassageField) {
        store.putAside(before, field.block)
        mentions.forget()
        state.value.replyTo?.let(::rememberAuthor)
        store.takeUp(field)
        store.resumeSaved(field)
    }

    private fun rememberAuthor(comment: PassageCommentResponse) {
        val author = state.value.mentionedBy(comment) ?: return
        val id = author.userId ?: return

        mentions.remember(id, author.pseudo.orEmpty())
    }

    fun open(blockIndex: Int, sending: Boolean, moved: MovedPassage?, anchors: ChapterAnchors?) {
        val previous = state.value
        val field = anchors.field(blockIndex)

        previous.draftBlock?.takeIf { it != blockIndex }?.let { store.leave(previous, it) }

        update { it.withThreadOpened(blockIndex, moved).copy(isSending = sending) }

        if (previous.draftBlock != blockIndex) store.comeBack(field)

        recovery.stopReading()

        if (sending || moved != null) return

        if (state.value.draft.isEmpty() && state.value.attachedGif == null) store.resumeLast(field)
        else catchUp(anchors)
    }

    /** Another screen may have sent the comment shown here, or gone on with it, while this one lay behind. */
    fun catchUp(anchors: ChapterAnchors?) {
        val now = state.value
        val field = anchors.field(now.threadBlock ?: return)

        if (now.isSending || now.moved != null || now.nothingTyped) return

        if (store.lostElsewhere(field)) {
            update { it.afterDraft(PassageSocialAction.CancelReply) }
            mentions.forget()
            store.takeUp(field)
            store.resumeSaved(field)
        }
    }

    fun close(anchors: ChapterAnchors?) {
        if (state.value.replyTo != null && state.value.nothingTyped) edit(PassageSocialAction.CancelReply, anchors)

        recovery.stopReading()
        mentions.cancelSearch()
        update { it.withThreadClosed() }
    }

    fun beginSend(block: Int, anchors: ChapterAnchors?): CreatePassageCommentRequest {
        recovery.stopReading()

        val current = state.value
        val users = mentions.mentionedUserIds(current.draft.trim())
        mentions.cancelSearch()
        update {
            it.copy(isSending = true, editing = false, error = null, highlightedCommentId = null,
                mentions = MentionSuggestionsUiState.Closed)
        }

        return current.commentRequest(block, users, anchors)
    }

    fun finishSend(result: ApiResult<PassageCommentResponse>, request: CreatePassageCommentRequest) {
        val current = state.value.draftBlock == request.blockIndex

        when (result) {
            is ApiResult.Success -> {
                store.posted(request)
                update { it.afterPost(request.blockIndex, result.data, request.parentId) }

                if (current) {
                    val field = PassageField(request.blockIndex, request.textHash)
                    mentions.forget()
                    store.takeUp(field)
                    store.resumeSaved(field)
                }
            }
            is ApiResult.Error -> {
                val message = result.toUiText()

                if (current) update { it.copy(isSending = false, editing = true, error = message) }
                else store.failed(request, message)
            }
        }
    }
}

private fun ChapterAnchors?.field(block: Int) = PassageField(block, anchorOf(block)?.textHash)

private val PassageSocialAction.Draft.opensComposer: Boolean
    get() = this is PassageSocialAction.StartReply || this == PassageSocialAction.SetEditing(true)

private val PassageSocialAction.Draft.changesContent: Boolean
    get() = when (this) {
        is PassageSocialAction.SetEditing, PassageSocialAction.DismissMentions,
        PassageSocialAction.OpenGifPicker, PassageSocialAction.CloseGifPicker -> false
        else -> true
    }
