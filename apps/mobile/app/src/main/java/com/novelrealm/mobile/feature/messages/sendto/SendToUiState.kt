package com.novelrealm.mobile.feature.messages.sendto

import com.novelrealm.client.model.MessageKind
import com.novelrealm.client.model.MessageShareResponse
import com.novelrealm.client.model.MessagingCandidateResponse
import com.novelrealm.client.model.MessagingReach
import com.novelrealm.mobile.core.data.messageoutbox.MESSAGE_LIMIT
import com.novelrealm.mobile.core.data.messageoutbox.MessageDraft
import com.novelrealm.mobile.core.ui.sendto.SendItem
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.paging.NextPage
import com.novelrealm.mobile.R
import java.util.UUID

/** The message the item makes, as the server will keep it. */
internal fun SendItem.draft(): MessageDraft = when (this) {
    is SendItem.Share -> MessageDraft(kind = card.kind(), share = card)
    is SendItem.Post -> MessageDraft(kind = MessageKind.POST, post = post)
}

/** A person the item may go to; [reach] stays null until the server said what a first message would meet. */
internal data class Recipient(val id: Long, val pseudo: String, val avatarUrl: String?,
    val conversationId: Long? = null, val reach: MessagingReach? = null) {
    val enabled get() = reach != MessagingReach.CLOSED && !pending
    val pending get() = reach == MessagingReach.PENDING
    val request get() = reach == MessagingReach.REQUEST
}

internal fun MessagingCandidateResponse.recipient() = Recipient(member.id, member.pseudo, member.avatarUrl,
    conversationId, reach)

/**
 * Where the sending to one person stands. Once [itemTaken], the item is sent or waits in the conversation, and a retry
 * sends the note alone; [refused] names what the server refused, which [error] explains.
 */
internal data class Delivery(
    val conversationId: Long? = null,
    val itemTaken: Boolean = false,
    val waiting: Boolean = false,
    val refused: List<String> = emptyList(),
    val error: UiText? = null,
)

/**
 * What the snackbar says once the sheet closed: « Envoyé », or « Envoyé à 3 personnes », that it leaves when the
 * network is back, or whom it did not reach. « Voir » opens [conversationId] for one person, the messages for several,
 * and is not offered when no conversation [holds] the item.
 */
internal data class SendReceipt(val message: UiText, val conversationId: Long?, val holds: Boolean,
    val id: String = UUID.randomUUID().toString())

/** [people] are those [found], which stay while the member types the next search. */
internal data class SendToUiState(
    val item: SendItem? = null,
    val query: String = "",
    val found: String = "",
    val recents: List<Recipient> = emptyList(),
    val people: List<Recipient> = emptyList(),
    val nextPage: NextPage = NextPage(),
    val loading: Boolean = true,
    val error: UiText? = null,
    val picked: List<Recipient> = emptyList(),
    val note: String = "",
    val deliveries: Map<Long, Delivery> = emptyMap(),
    /** The parcel on its way, which holds the sheet until each person has it. */
    val parcel: SendParcel? = null,
    /** Everyone has the item, or will: the sheet closes. */
    val done: Boolean = false,
    val receipts: List<SendReceipt> = emptyList(),
) {
    val sending: Boolean get() = parcel != null

    val pickedIds: Set<Long> get() = picked.mapTo(mutableSetOf()) { it.id }

    /** The people who did not get everything at the last try. */
    val failed: List<Recipient> get() = picked.filter { deliveries[it.id]?.error != null }

    val canSend: Boolean get() = !sending && picked.isNotEmpty() && noteFits

    /** A note too long for a message is kept whole and waits to be shortened, as a post does. */
    val noteFits: Boolean get() = note.length <= MESSAGE_LIMIT

    /** Whether [person] gets the note as a second message: a request holds only the item. */
    fun withText(person: Recipient): Boolean = note.isNotBlank() && !person.request

    /** A person who got everything already, or will, is shown so and is not sent it again. */
    fun sent(person: Recipient): Boolean = deliveries[person.id]?.let { it.error == null } ?: false

    fun waiting(person: Recipient): Boolean = sent(person) && deliveries[person.id]?.waiting == true
}

internal sealed interface SendToAction {
    /** The sheet opens on [item], or comes back after a rotation with its pick. */
    data class Open(val item: SendItem) : SendToAction

    /** The sheet closed: what it was sending goes on, and says how it ended in [SendToUiState.receipts]. */
    data object Close : SendToAction
    data class Search(val query: String) : SendToAction
    data object More : SendToAction
    data object RetryMore : SendToAction
    data object Retry : SendToAction
    data class Toggle(val person: Recipient) : SendToAction
    data class Note(val text: String) : SendToAction
    data object Send : SendToAction

    /** The snackbar of the receipt [id] went away. */
    data class Acknowledge(val id: String) : SendToAction
}

/**
 * Before typing, the recent conversations then the people followed; while typing, the results. The people picked
 * elsewhere stay in sight at the start, so a search never hides a check, and a person picked shows as picked.
 */
internal fun SendToUiState.rows(): List<Recipient> {
    val listed = (if (query.isBlank()) recents + people else people).distinctBy { it.id }
    val shown = listed.mapTo(mutableSetOf()) { it.id }
    val picks = picked.associateBy { it.id }

    return picked.filterNot { it.id in shown } + listed.map { picks[it.id] ?: it }
}

internal fun SendToUiState.buttonLabel(): UiText = when {
    sending -> UiText.Resource(R.string.messages_send_progress)
    failed.isNotEmpty() -> UiText.Resource(R.string.messages_send_retry)
    picked.size > 1 -> UiText.Plural(R.plurals.messages_send_many, picked.size)
    else -> UiText.Resource(R.string.messages_send_label)
}

/** The reach line of New message, for the people picked whose message will wait in their requests. */
internal fun SendToUiState.reachLine(): UiText? {
    val requests = picked.filter { it.request && !sent(it) }

    return when {
        requests.isEmpty() -> null
        picked.size == 1 -> UiText.Resource(R.string.messages_send_request_one)
        else -> UiText.Resource(R.string.messages_send_request_many, listOf(names(requests)))
    }
}

/** A request holds a single message: the people it goes to get the item without the note. */
internal fun SendToUiState.noteLine(): UiText? =
    if (note.isNotBlank() && picked.any { it.request && !sent(it) }) {
        UiText.Resource(R.string.messages_send_request_note)
    } else null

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

private const val NAMED = 2

private fun names(people: List<Recipient>): UiText = when {
    people.size == 1 -> UiText.Raw(people.single().pseudo)
    people.size == NAMED -> UiText.Resource(R.string.messages_send_names_two,
        listOf(people[0].pseudo, people[1].pseudo))
    else -> UiText.Plural(R.plurals.messages_send_names_many, people.size - NAMED,
        listOf(people[0].pseudo, people[1].pseudo, people.size - NAMED))
}

/** The kind of message the card makes: a quote, a chapter, else the novel. */
private fun MessageShareResponse.kind(): MessageKind = when {
    quoteId != null -> MessageKind.QUOTE
    chapterId != null -> MessageKind.CHAPTER
    else -> MessageKind.NOVEL
}
