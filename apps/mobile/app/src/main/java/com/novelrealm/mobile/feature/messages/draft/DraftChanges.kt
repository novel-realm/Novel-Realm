package com.novelrealm.mobile.feature.messages.draft

import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.DirectMentionResponse
import com.novelrealm.client.model.DirectMessageResponse
import com.novelrealm.client.model.EditRequest
import com.novelrealm.client.model.MessageKind
import com.novelrealm.client.model.ReplyResponse
import com.novelrealm.mobile.core.data.messageoutbox.MENTION_LIMIT
import com.novelrealm.mobile.core.data.messageoutbox.MessageDraft
import com.novelrealm.mobile.core.data.messageoutbox.UnsentMessages
import com.novelrealm.mobile.feature.messages.conversation.ConversationAction
import com.novelrealm.mobile.feature.messages.conversation.ConversationUiState
import com.novelrealm.mobile.feature.messages.conversation.messageVeil

internal fun MessageDraft.editRequest() = EditRequest(text.trim(), mentionedIds, spoiler)

/** A draft can edit a message older than the pages currently loaded. */
internal fun UnsentMessages.reopened(current: ConversationUiState): UnsentMessages {
    val updated = if (current.messages.any { it.id == draft.editingId && it.removed }) withoutEdit() else this

    return updated.copy(draft = updated.draft.refreshed(current), stash = updated.stash?.refreshed(current),
        pending = pending.map { it.copy(draft = it.draft.refreshed(current)) })
}

private fun MessageDraft.refreshed(current: ConversationUiState): MessageDraft {
    val target = reply ?: return this
    val root = current.messages.firstOrNull { it.id == target.id }
    // Another reply can carry the updated preview even when the original has scrolled out of the saved page.
    val preview = root?.replyPreview(current) ?: current.messages.lastOrNull { it.reply?.id == target.id }?.reply
        ?: target.copy(excerpt = null)

    return if (preview == target) this else copy(reply = preview)
}

internal fun UnsentMessages.composed(action: ConversationAction, current: ConversationUiState): UnsentMessages =
    when (action) {
        is ConversationAction.Text -> copy(draft = draft.withText(action.value))
        ConversationAction.ToggleSpoiler -> copy(draft = draft.copy(spoiler = !draft.spoiler))
        is ConversationAction.Reply -> {
            val original = if (draft.editingId != null) withoutEdit() else this

            original.copy(draft = original.draft.copy(reply = action.message.replyPreview(current)))
        }
        is ConversationAction.Edit -> copy(stash = stash ?: draft, draft = MessageDraft(
            text = action.message.text.orEmpty(), editingId = action.message.id, mentions = action.message.mentions,
            spoiler = action.message.spoiler, kind = action.message.kind))
        is ConversationAction.Gif -> copy(draft = draft.withoutAttachment().copy(kind = MessageKind.GIF,
            gif = action.gif))
        is ConversationAction.Share -> copy(draft = draft.withoutAttachment().copy(kind = action.kind,
            share = action.card, book = action.book, print = action.print))
        is ConversationAction.Mention -> copy(draft = draft.withText(action.text, action.member))
        ConversationAction.CancelContext ->
            if (draft.editingId != null) withoutEdit() else copy(draft = draft.copy(reply = null))
        ConversationAction.ClearAttachment ->
            copy(draft = draft.withoutAttachment())
        else -> this
    }

/** Retyping an erased handle as plain text must not restore the old selection. */
private fun MessageDraft.withText(text: String, picked: DirectMemberResponse? = null): MessageDraft {
    val changed = copy(text = text)

    if (mentions.isEmpty() && picked == null) return changed

    val written = changed.mentionedIds
    val kept = mentions.filter { it.id in written && it.id != picked?.id }
    val next = if (picked == null) kept else (kept + picked.asMention()).take(MENTION_LIMIT)

    return changed.copy(mentions = next)
}

private fun DirectMemberResponse.asMention() = DirectMentionResponse(avatarUrl, deleted, id, pseudo, handle = pseudo)

private fun DirectMessageResponse.replyPreview(current: ConversationUiState): ReplyResponse {
    val mine = senderId != current.chat?.member?.id
    val hidden = !mine && (id in current.revealed || messageVeil(mine) != null)

    return ReplyResponse(text.takeUnless { hidden || removed }, id, kind, removed, senderId, hidden)
}
