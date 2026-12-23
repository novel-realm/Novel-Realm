package com.novelrealm.mobile.core.data.messageoutbox

import com.novelrealm.client.model.DirectMessageResponse
import com.novelrealm.mobile.core.network.ApiResult
import java.time.Instant
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/**
 * A message on its way: sending, [waiting] to go again on its own, or [failed] until the member acts on it. Its [key]
 * is the client id the server stores it once under. A note [follows] the card it speaks of, and is refused with it.
 */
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
        share = draft.share, post = draft.post, status = null, text = draft.text)

    companion object {
        fun from(draft: MessageDraft, at: Instant = Instant.now()) =
            PendingMessage(UUID.randomUUID().toString(), draft, at.toString())

        /** The words that go with the message [card], when there is one to follow. */
        fun note(text: String, card: String?) = from(MessageDraft(text = text)).copy(follows = card)
    }
}
