package com.novelrealm.mobile.core.data.messageoutbox

import com.novelrealm.client.model.DirectMessageResponse
import com.novelrealm.client.model.MessageKind
import com.novelrealm.mobile.core.data.card.prints.delivery.PrintSender
import com.novelrealm.mobile.core.data.card.prints.delivery.withPrint
import com.novelrealm.mobile.core.data.messages.MessageRepository
import com.novelrealm.mobile.core.network.ApiResult
import java.time.Instant
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/** Older apps queued the note separately with a [follows] key so a refusal stops both entries. */
@Serializable
internal data class PendingMessage(val key: String, val draft: MessageDraft, val time: String,
    val failed: Boolean = false, val waiting: Boolean = false, val follows: String? = null,
    @Transient val refusal: ApiResult.Error? = null) {
    val clientId: UUID get() = UUID.fromString(key)

    /** Being sent, or about to be: the member can no longer take it back. */
    val leaving: Boolean get() = !failed && !waiting

    fun postponed(): PendingMessage = copy(waiting = true, failed = false, refusal = null)

    fun refused(why: ApiResult.Error? = null): PendingMessage = copy(failed = true, waiting = false, refusal = why)

    fun sending(): PendingMessage = copy(failed = false, waiting = false, refusal = null)

    fun bubble(chatId: Long, senderId: Long) = DirectMessageResponse(clientId, chatId, time, editedAt = null,
        gifUrl = draft.gif?.url, gifPreviewUrl = draft.gif?.previewUrl, gifId = draft.gif?.id,
        gifWidth = draft.gif?.width, gifHeight = draft.gif?.height, id = 0, kind = draft.kind,
        mentions = draft.mentions, reactions = emptyList(), removed = false, reply = draft.reply, senderId = senderId,
        share = draft.share, post = draft.post, status = null, text = draft.text, spoiler = draft.spoiler)

    companion object {
        fun from(draft: MessageDraft, at: Instant = Instant.now()) =
            PendingMessage(UUID.randomUUID().toString(), draft, at.toString())
    }
}

internal suspend fun PendingMessage.send(
    conversation: Long,
    messages: MessageRepository,
    cards: PrintSender,
    remember: suspend (PendingMessage) -> Boolean,
): ApiResult<DirectMessageResponse> {
    val quote = draft.share?.takeIf { draft.kind == MessageKind.QUOTE && it.quotePostId == null }?.quoteId
    val print = draft.print

    if (quote == null || print == null) return messages.send(conversation, draft.request(clientId))

    return cards.withPrint(quote, print) { ready ->
        val sent = draft.copy(print = ready)

        if (ready == print || remember(copy(draft = sent))) messages.send(conversation, sent.request(clientId))
        else ApiResult.Error(null, "Message not stored")
    }
}

internal suspend fun AccountMessages.remember(
    id: Long,
    prepared: PendingMessage,
    lock: Any,
    current: () -> Boolean,
): Boolean {
    val stillSending = { current() && of(id).next?.key == prepared.key }

    synchronized(lock) {
        if (!stillSending()) return false

        change(id) { it.marked(prepared.key) { prepared } }
    }

    return saved() && synchronized(lock, stillSending)
}
