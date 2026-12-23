package com.novelrealm.mobile.feature.messages.sendto

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.messageoutbox.MessageDraft
import com.novelrealm.mobile.core.data.messageoutbox.MessageOutboxRepository
import com.novelrealm.mobile.core.data.messageoutbox.PendingMessage
import com.novelrealm.mobile.core.data.messageoutbox.givingBack
import com.novelrealm.mobile.core.data.messageoutbox.keeping
import com.novelrealm.mobile.core.data.messageoutbox.of
import com.novelrealm.mobile.core.data.messages.ConversationRepository
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.error.catalogueText
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.core.ui.sendto.SendItem
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** One press of « Envoyer »: the item and the note, as they go to every person picked. */
internal data class SendParcel(val item: SendItem, val note: String, val id: String = UUID.randomUUID().toString())

/**
 * Puts the item, then the note as a second message, behind what already waits in the conversation of one person, opened
 * first when they have none: only that needs the server, so without a network the item waits like any message. A
 * request holds the item alone: the note waits in the field of the conversation, for the member to send once accepted.
 */
internal class SendDelivery(private val conversations: ConversationRepository,
    private val outbox: MessageOutboxRepository) {
    /** Returns once the server answered for each message or could not be reached; a retry goes on [from] the last. */
    suspend fun deliver(person: Recipient, parcel: SendParcel, from: Delivery): Delivery {
        val chat = from.conversationId ?: person.conversationId ?: when (val opened = conversations.open(person.id)) {
            is ApiResult.Success -> opened.data.id
            is ApiResult.Error -> return from.copy(error = opened.deliveryError())
        }

        val item = parcel.item.takeUnless { from.itemTaken }?.let { PendingMessage.from(it.draft()) }
        val words = parcel.note.takeIf(String::isNotBlank)
        val note = words?.takeUnless { person.request }?.let { PendingMessage.note(it, item?.key) }
        val kept = words?.takeIf { person.request }
        val left = settled(chat, listOfNotNull(item, note), kept)
        val refused = left.filter { it.failed }

        return Delivery(chat, itemTaken = item == null || refused.none { it.key == item.key },
            waiting = left.any { it.waiting }, refused = refused.map { it.key }, kept = kept,
            error = refused.firstOrNull()?.let { it.refusal?.deliveryError() ?: CLOSED })
    }

    /** The sheet shows what was refused and offers to send it again: the conversation no longer does. */
    fun takeBack(delivery: Delivery) {
        val chat = delivery.conversationId ?: return

        delivery.refused.forEach { outbox.takeOut(chat, it) }
        delivery.kept?.let { note -> outbox.change(chat) { it.givingBack(note) } }
    }

    /** The messages of [entries] the server did not take, once it is known of each; [kept] stays in the field. */
    private suspend fun settled(chat: Long, entries: List<PendingMessage>, kept: String?): List<PendingMessage> {
        val keys = entries.mapTo(mutableSetOf()) { it.key }

        outbox.send(chat) { unsent ->
            unsent.with(entries).let { if (kept == null) it else it.keeping(MessageDraft(kept)) }
        }

        return outbox.unsent.map { unsent -> unsent.of(chat).pending.filter { it.key in keys } }
            .first { left -> left.none { it.leaving } }
    }
}

private const val TOO_MANY_REQUESTS = 429
private val CLOSED = UiText.Resource(R.string.messages_send_closed)

/** Short enough to sit under a name: what kept the item from this person. */
private fun ApiResult.Error.deliveryError(): UiText = catalogueText() ?: when (code) {
    HTTP_FORBIDDEN -> CLOSED
    TOO_MANY_REQUESTS -> UiText.Resource(R.string.messages_feedback_too_many_requests)
    else -> toUiText()
}
