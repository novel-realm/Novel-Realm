package com.novelrealm.mobile.feature.messages.draft

import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.DirectMentionResponse
import com.novelrealm.client.model.DirectMessageResponse
import com.novelrealm.client.model.EditRequest
import com.novelrealm.client.model.MessageKind
import com.novelrealm.client.model.MessagingReach
import com.novelrealm.client.model.MessagingStreamResponse
import com.novelrealm.client.model.ReplyResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.messagecache.readOnly
import com.novelrealm.mobile.core.data.messageoutbox.MENTION_LIMIT
import com.novelrealm.mobile.core.data.messageoutbox.MessageDraft
import com.novelrealm.mobile.core.data.messageoutbox.MessageOutboxRepository
import com.novelrealm.mobile.core.data.messageoutbox.PendingMessage
import com.novelrealm.mobile.core.data.messageoutbox.SendOutcome
import com.novelrealm.mobile.core.data.messageoutbox.UnsentMessages
import com.novelrealm.mobile.core.data.messageoutbox.of
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.hasReason
import com.novelrealm.mobile.feature.messages.bubble.editable
import com.novelrealm.mobile.feature.messages.chrome.wording
import com.novelrealm.mobile.feature.messages.conversation.ConversationAction
import com.novelrealm.mobile.feature.messages.conversation.ConversationNotice
import com.novelrealm.mobile.feature.messages.conversation.ConversationUiState
import com.novelrealm.mobile.feature.messages.thread.ConversationUpdates
import com.novelrealm.mobile.feature.messages.thread.changeTo
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

/**
 * The field and the unsent messages of the open conversation, as [outbox] keeps and sends them whatever becomes of the
 * screen. This side shows them, and asks for the conversation again through [refresh] once the server settled one,
 * with what it changed when it took it.
 */
internal class ConversationOutbox(private val updates: ConversationUpdates,
    private val outbox: MessageOutboxRepository,
    private val refresh: suspend (Set<MessagingStreamResponse>) -> Unit) {
    private var sent: SentDraft? = null

    /** Shows what the conversation [id] kept, then what becomes of it, for as long as the screen lives. */
    suspend fun follow(id: Long): Unit = coroutineScope {
        change { it.reopened(updates.snapshot().messages) }
        launch {
            outbox.outcomes.filter { it.conversationId == id }.collect { outcome ->
                if (outcome is SendOutcome.Declined) giveBack(outcome.keys) else updates.hear(outcome)

                val stored = (outcome as? SendOutcome.Sent)?.message
                launch { refresh(stored?.let { changeTo(id, it.id) }.orEmpty()) }
            }
        }

        outbox.unsent.collect { unsent -> updates.show(unsent.of(id)) }
    }

    fun compose(action: ConversationAction) {
        change { it.composed(action) }

        val state = updates.snapshot()

        when (action) {
            is ConversationAction.Reply, is ConversationAction.Edit ->
                updates.submit { it.copy(focusField = true) }
            is ConversationAction.Mention -> if (state.draft.mentions.none { it.id == action.member.id }) {
                // The name stays in the text as plain words: the member hears it, as under a chapter.
                updates.notify(ConversationNotice(UiText.Plural(R.plurals.error_api_too_many_message_mentions,
                    MENTION_LIMIT)))
            }
            else -> Unit
        }
    }

    suspend fun send() {
        val current = updates.snapshot()
        val id = current.chat?.id ?: return
        val draft = current.draft

        when {
            !current.canWrite || !draft.valid || current.busy -> Unit
            draft.editingId != null -> edit(id, draft, draft.editingId)
            else -> sendNew(id, current)
        }
    }

    fun retry(key: UUID) {
        val chat = updates.snapshot().chat?.takeUnless { it.readOnly } ?: return

        outbox.send(chat.id) { it.retried(key.toString()) }
    }

    /** Puts an unsent message back in the field, unless it is leaving or something is written there. */
    fun rework(key: UUID) {
        change { it.reworked(key.toString()) }
        updates.submit { it.copy(focusField = true) }
    }

    /** Takes an unsent message out, so that it no longer leaves, and returns what puts it back; null once it leaves. */
    fun takeOut(key: UUID): (() -> Unit)? {
        val taken = updates.snapshot().chat?.let { outbox.takeOut(it.id, key.toString()) } ?: return null

        return { outbox.putBack(taken) }
    }

    /** Drops the messages the server already shows, and stops those of a conversation that closed. */
    fun reconcile() {
        val current = updates.snapshot()
        val peer = current.chat?.takeIf { it.readOnly }?.member
        val confirmed = current.messages.confirmedKeys()

        change { unsent -> unsent.without(confirmed).let { if (peer == null) it else it.closed(peer) } }
    }

    /** A request holds one message, the card before its text: what it has no room for stays in the field, for later. */
    private fun sendNew(id: Long, current: ConversationUiState) {
        val parts = current.draft.split()
        val room = when {
            !current.firstRequest -> parts.size
            current.requestTaken -> 0
            else -> 1
        }

        if (room < parts.size) {
            updates.notify(ConversationNotice(UiText.Resource(R.string.messages_outbox_request_one_message)))
        }

        if (room == 0) return

        val now = Instant.now()
        val left = parts.drop(room).firstOrNull() ?: MessageDraft()
        val entries = parts.take(room).mapIndexed { index, part ->
            PendingMessage.from(part, now.plusMillis(index.toLong()))
        }

        sent = SentDraft(current.draft, entries, left)
        outbox.send(id) { it.with(entries).copy(draft = left) }
        updates.show(outbox.unsent.value.of(id))
    }

    private suspend fun edit(id: Long, draft: MessageDraft, messageId: Long) {
        updates.submit { it.copy(busy = true) }

        when (val result = outbox.messages.edit(id, messageId, EditRequest(draft.text.trim(), draft.mentionedIds))) {
            is ApiResult.Success -> {
                updates.submit { current ->
                    current.copy(messages = current.messages.map { if (it.id == messageId) result.data else it })
                }

                change { if (it.draft == draft) it.withoutEdit() else it.copy(stash = null) }
            }
            is ApiResult.Error -> updates.notify(ConversationNotice(result.wording()))
        }

        updates.submit { it.copy(busy = false) }
        refresh(changeTo(id, messageId))
    }

    /**
     * Declining the rules returns the unposted attachment and text to the field together, unless it was used since, and
     * says what the message needs to leave.
     */
    private fun giveBack(declined: Set<String>) {
        updates.notify(ConversationNotice(UiText.Resource(R.string.error_api_community_terms_required)))

        val (draft, entries, left) = sent ?: return
        val unposted = entries.filter { it.key in declined }
        val restored = if (unposted == entries) draft else unposted.firstOrNull()?.draft ?: return
        val keys = unposted.mapTo(mutableSetOf()) { it.key }

        change { if (it.draft.blank || it.draft == left) it.without(keys).copy(draft = restored) else it }
    }

    private fun change(change: (UnsentMessages) -> UnsentMessages) {
        val id = updates.snapshot().chat?.id ?: return

        outbox.change(id, change)
        updates.show(outbox.unsent.value.of(id))
    }
}

/**
 * The last draft sent, the messages it made and what it [left] in the field: declining the rules of the community gives
 * it back whole.
 */
private data class SentDraft(val draft: MessageDraft, val entries: List<PendingMessage>, val left: MessageDraft)

private fun ConversationUpdates.show(unsent: UnsentMessages) = submit { state ->
    state.copy(draft = unsent.draft, stash = unsent.stash,
        pending = unsent.without(state.messages.confirmedKeys()).pending)
}

private fun ConversationUpdates.hear(outcome: SendOutcome) {
    if (outcome is SendOutcome.Sent && outcome.message != null) submit { state ->
        state.copy(pending = state.pending.filterNot { it.clientId == outcome.message.clientId },
            messages = (state.messages + outcome.message).distinctBy { it.id }.sortedBy { it.id })
    }

    if (outcome is SendOutcome.Refused) when {
        outcome.error.hasReason("RECIPIENT_REFUSES_MESSAGES", HTTP_FORBIDDEN) ->
            submit { it.copy(reach = MessagingReach.CLOSED) }
        outcome.awaitsAcceptance ->
            notify(ConversationNotice(UiText.Resource(R.string.messages_outbox_request_one_message)))
        else -> notify(ConversationNotice(outcome.error.wording()))
    }
}

private fun List<DirectMessageResponse>.confirmedKeys(): Set<String> =
    mapNotNullTo(mutableSetOf()) { it.clientId?.toString() }

/** An edit left in the field is only taken up again while the server still accepts it. */
private fun UnsentMessages.reopened(messages: List<DirectMessageResponse>): UnsentMessages {
    val edited = draft.editingId ?: return this
    val open = messages.any { it.id == edited && it.editable(Instant.now()) }

    return if (open) this else withoutEdit()
}

private fun UnsentMessages.composed(action: ConversationAction): UnsentMessages = when (action) {
    is ConversationAction.Text -> copy(draft = draft.copy(text = action.value))
    is ConversationAction.Reply ->
        copy(draft = draft.copy(reply = action.message.replyPreview(), editingId = null))
    is ConversationAction.Edit -> copy(stash = stash ?: draft, draft = MessageDraft(
        text = action.message.text.orEmpty(), editingId = action.message.id, mentions = action.message.mentions))
    is ConversationAction.Gif -> copy(draft = draft.copy(kind = MessageKind.GIF, gif = action.gif, share = null))
    is ConversationAction.Share -> copy(draft = draft.copy(kind = action.kind, share = action.card, gif = null))
    is ConversationAction.Mention -> copy(draft = draft.mentioning(action))
    ConversationAction.CancelContext ->
        if (draft.editingId != null) withoutEdit() else copy(draft = draft.cancelled())
    ConversationAction.ClearAttachment ->
        copy(draft = MessageDraft(text = draft.text, mentions = draft.mentions, reply = draft.reply))
    else -> this
}

/** The members whose name the text lost since they were picked no longer count towards the limit. */
private fun MessageDraft.mentioning(mention: ConversationAction.Mention): MessageDraft {
    val member = mention.member
    val written = copy(text = mention.text).mentionedIds
    val others = mentions.filter { it.id in written && it.id != member.id }

    return copy(text = mention.text, mentions = (others + member.asMention()).take(MENTION_LIMIT))
}

private fun DirectMemberResponse.asMention() = DirectMentionResponse(avatarUrl, deleted, id, pseudo, handle = pseudo)

private fun DirectMessageResponse.replyPreview() = ReplyResponse(text, id, kind, removed, senderId)
