package com.novelrealm.mobile.feature.messages.sendto

import com.novelrealm.client.model.MessageKind
import com.novelrealm.client.model.MessageShareResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.messageoutbox.MessageDraft
import com.novelrealm.mobile.core.data.messageoutbox.MessageOutboxRepository
import com.novelrealm.mobile.core.data.messageoutbox.PendingMessage
import com.novelrealm.mobile.core.data.messageoutbox.of
import com.novelrealm.mobile.core.designsystem.count.namesAndOthers
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.error.catalogueText
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.core.ui.sendto.Recipient
import com.novelrealm.mobile.core.data.sendto.SendItem
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** One press of « Envoyer »: the item and the note, as they go to every person picked. */
internal class SendParcel(val draft: MessageDraft, val account: Long?)

internal class SendDelivery(private val outbox: MessageOutboxRepository) {
    suspend fun deliver(person: Recipient, parcel: SendParcel, from: Delivery): Delivery {
        val entry = PendingMessage.from(parcel.draft)
        val chat = from.conversationId ?: person.conversationId

        if (chat != null) {
            outbox.firstMessages.attach(person.id, chat, parcel.account)
            outbox.send(chat) { if (parcel.account == outbox.account) it.with(listOf(entry)) else it }

            return receipt(chat, entry)
        }

        return when (val opened = outbox.firstMessages.send(person.id, entry, parcel.account)) {
            is ApiResult.Success -> receipt(opened.data, entry)
            is ApiResult.Error -> from.copy(error = opened.deliveryError())
            null -> Delivery(waiting = true)
        }
    }

    private suspend fun receipt(chat: Long, entry: PendingMessage): Delivery {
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

internal fun SendItem.draft(): MessageDraft = when (this) {
    is SendItem.Share -> MessageDraft(kind = card.kind(), share = card, print = print,
        quoteMessageId = quoteMessageId)
    is SendItem.Post -> MessageDraft(kind = MessageKind.POST, post = post)
}

internal fun SendToUiState.buttonLabel(): UiText = when {
    sending -> UiText.Resource(R.string.messages_send_progress)
    failed.isNotEmpty() -> UiText.Resource(R.string.messages_send_retry)
    picked.size > 1 -> UiText.Plural(R.plurals.messages_send_many, picked.size)
    else -> UiText.Resource(R.string.messages_send_label)
}

internal fun SendToUiState.reachLine(): UiText? {
    val requests = picked.filter { it.request && !sent(it) }

    return when {
        requests.isEmpty() -> null
        picked.size == 1 -> UiText.Resource(R.string.messages_send_request_one)
        else -> UiText.Resource(R.string.messages_send_request_many, listOf(names(requests)))
    }
}

internal fun SendToUiState.failureLine(): UiText? = failureOf(failed, deliveries)

private fun failureOf(failed: List<Recipient>, deliveries: Map<Long, Delivery>): UiText? {
    val reason = failed.firstNotNullOfOrNull { deliveries[it.id]?.error } ?: return null

    return UiText.Resource(R.string.messages_send_failed, listOf(names(failed), reason))
}

/** How the item went to [people]: whom it did not reach comes first, then that it waits for the network. */
internal fun receiptOf(people: List<Recipient>, deliveries: Map<Long, Delivery>): SendReceipt {
    val theirs = people.mapNotNull { deliveries[it.id] }
    val failure = failureOf(people.filter { deliveries[it.id]?.error != null }, deliveries)
    val message = when {
        failure != null -> failure
        theirs.any { it.waiting } -> UiText.Resource(R.string.messages_send_receipt_waiting)
        people.size > 1 -> UiText.Plural(R.plurals.messages_send_receipt_many, people.size)
        else -> UiText.Resource(R.string.messages_send_receipt_one)
    }

    return SendReceipt(message, people.singleOrNull()?.let { deliveries[it.id]?.conversationId },
        holds = theirs.any { it.conversationId != null })
}

private fun names(people: List<Recipient>): UiText =
    namesAndOthers(people.map { UiText.Raw(it.pseudo) }, people.size)

private fun MessageShareResponse.kind(): MessageKind = when {
    quoteText != null || quoteId != null || quotePostId != null -> MessageKind.QUOTE
    chapterId != null -> MessageKind.CHAPTER
    else -> MessageKind.NOVEL
}
