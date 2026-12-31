package com.novelrealm.mobile.feature.messages.draft

import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.client.model.DirectMessageResponse
import com.novelrealm.client.model.MessagingReach
import com.novelrealm.client.model.MessagingStreamResponse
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
import com.novelrealm.mobile.feature.messages.chrome.wording
import com.novelrealm.mobile.feature.messages.conversation.ConversationAction
import com.novelrealm.mobile.feature.messages.conversation.ConversationNotice
import com.novelrealm.mobile.feature.messages.conversation.ConversationUiState
import com.novelrealm.mobile.feature.messages.thread.ConversationUpdates
import com.novelrealm.mobile.feature.messages.thread.changeTo
import java.net.HttpURLConnection.HTTP_FORBIDDEN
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
    private val author = outbox.account
    private var lastSentKey: String? = null
    val account get() = outbox.account

    /** Shows what [chat] kept, then what becomes of it, for as long as the screen lives. */
    suspend fun follow(chat: DirectConversationResponse): Unit = coroutineScope {
        val id = chat.id
        launch {
            outbox.outcomes.filter { it.conversationId == id }.collect { outcome ->
                if (outcome is SendOutcome.Declined) giveBack(outcome.keys) else updates.hear(outcome)

                val stored = (outcome as? SendOutcome.Sent)?.message
                launch { refresh(stored?.let { changeTo(id, it.id) }.orEmpty()) }
            }
        }

        outbox.firstMessages.attach(chat, author)

        // A cached withdrawal can restore the draft before the network answers. Type into that same draft.
        outbox.change(id) { it.reopened(updates.snapshot()) }
        outbox.unsent.collect { unsent -> updates.show(unsent.of(id)) }
    }

    fun compose(action: ConversationAction) {
        val current = updates.snapshot()

        change { it.composed(action, current) }

        val state = updates.snapshot()

        when (action) {
            is ConversationAction.Reply, is ConversationAction.Edit, is ConversationAction.Share,
            is ConversationAction.Gif ->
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

    fun forgetEdit(id: Long) = change { it.forgetEdit(id) }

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

        change { unsent ->
            val remaining = unsent.without(confirmed).reopened(current)

            if (peer == null) remaining else remaining.closed(peer)
        }
    }

    private fun sendNew(id: Long, current: ConversationUiState) {
        if (current.requestTaken) {
            updates.notify(ConversationNotice(UiText.Resource(R.string.messages_outbox_request_one_message)))

            return
        }

        val entry = PendingMessage.from(current.draft)

        lastSentKey = entry.key
        outbox.send(id) { it.with(listOf(entry)).copy(draft = MessageDraft()) }
        updates.show(outbox.unsent.value.of(id))
    }

    private suspend fun edit(id: Long, draft: MessageDraft, messageId: Long) {
        updates.submit { it.copy(busy = true) }

        when (val result = outbox.messages.edit(id, messageId, draft.editRequest())) {
            is ApiResult.Success -> {
                updates.submit { current ->
                    current.copy(messages = current.messages.map { if (it.id == messageId) result.data else it })
                }

                change {
                    if (it.draft == draft || it.edits[messageId] == draft) it.forgetEdit(messageId) else it
                }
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

        val key = lastSentKey?.takeIf { it in declined } ?: return

        change { it.reworked(key) }
    }

    private fun change(change: (UnsentMessages) -> UnsentMessages) {
        val id = updates.snapshot().chat?.id ?: return

        outbox.change(id, change)
        updates.show(outbox.unsent.value.of(id))
    }
}

private fun ConversationUpdates.show(unsent: UnsentMessages) = submit { state ->
    val current = unsent.without(state.messages.confirmedKeys()).reopened(state)

    state.copy(draft = current.draft, pending = current.pending)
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
