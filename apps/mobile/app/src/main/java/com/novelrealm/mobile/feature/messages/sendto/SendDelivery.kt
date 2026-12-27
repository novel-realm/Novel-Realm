package com.novelrealm.mobile.feature.messages.sendto

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.messageoutbox.MessageDraft
import com.novelrealm.mobile.core.data.messageoutbox.MessageOutboxRepository
import com.novelrealm.mobile.core.data.messageoutbox.PendingMessage
import com.novelrealm.mobile.core.data.messageoutbox.of
import com.novelrealm.mobile.core.data.messages.ConversationRepository
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.error.catalogueText
import com.novelrealm.mobile.core.ui.error.toUiText
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** One press of « Envoyer »: the item and the note, as they go to every person picked. */
internal class SendParcel(val draft: MessageDraft, val account: Long?)

internal class SendDelivery(private val conversations: ConversationRepository,
    private val outbox: MessageOutboxRepository) {
    suspend fun deliver(person: Recipient, parcel: SendParcel, from: Delivery): Delivery {
        val chat = from.conversationId ?: person.conversationId ?: when (val opened = conversations.open(person.id)) {
            is ApiResult.Success -> opened.data.id
            is ApiResult.Error -> return from.copy(error = opened.deliveryError())
        }

        val entry = PendingMessage.from(parcel.draft)

        outbox.send(chat) { if (parcel.account == outbox.account) it.with(listOf(entry)) else it }

        val left = outbox.unsent.map { unsent -> unsent.of(chat).pending.find { it.key == entry.key } }
            .first { it?.leaving != true }

        return if (left?.failed == true) {
            Delivery(chat, refused = entry.key, error = left.refusal?.deliveryError() ?: CLOSED)
        } else Delivery(chat, waiting = left?.waiting == true)
    }

    /** The sheet shows what was refused and offers to send it again. */
    fun takeBack(delivery: Delivery) {
        val chat = delivery.conversationId ?: return

        delivery.refused?.let { outbox.takeOut(chat, it) }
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
