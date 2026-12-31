package com.novelrealm.mobile.feature.messages.sendto

import com.novelrealm.mobile.core.data.messageoutbox.MESSAGE_LIMIT
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.paging.NextPage
import com.novelrealm.mobile.core.ui.sendto.Recipient
import com.novelrealm.mobile.core.data.sendto.SendItem
import com.novelrealm.mobile.core.data.sendto.SendStart
import com.novelrealm.mobile.core.ui.sendto.merged
import java.util.UUID
import kotlinx.serialization.Serializable

internal data class Delivery(
    val conversationId: Long? = null,
    val waiting: Boolean = false,
    val refused: String? = null,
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
    val start: SendStart = SendStart.Grid,
    val query: String = "",
    val found: String = "",
    val recents: List<Recipient> = emptyList(),
    val people: List<Recipient> = emptyList(),
    val closed: Set<Long> = emptySet(),
    val nextPage: NextPage = NextPage(),
    val loading: Boolean = true,
    val error: UiText? = null,
    val picked: List<Recipient> = emptyList(),
    val note: String = "",
    val spoiler: Boolean = false,
    val deliveries: Map<Long, Delivery> = emptyMap(),
    /** The parcel on its way, which holds the sheet until each person has it. */
    val parcel: SendParcel? = null,
    /** Everyone has the item, or will: the sheet closes. */
    val done: Boolean = false,
    val receipts: List<SendReceipt> = emptyList(),
) {
    val inheritedSpoiler: Boolean get() = item is SendItem.Share && item.quoteMessageId != null && item.card.spoiler

    val sending: Boolean get() = parcel != null

    val pickedIds: Set<Long> get() = picked.mapTo(mutableSetOf()) { it.id }

    /** The people who did not get everything at the last try. */
    val failed: List<Recipient> get() = picked.filter { deliveries[it.id]?.error != null }

    val canSend: Boolean get() = !sending && !done && picked.any { !sent(it) } && noteFits

    /** A note too long for a message is kept whole and waits to be shortened, as a post does. */
    val noteFits: Boolean get() = note.codePointCount(0, note.length) <= MESSAGE_LIMIT

    /** A person who got everything already, or will, is shown so and is not sent it again. */
    fun sent(person: Recipient): Boolean = deliveries[person.id]?.let { it.error == null } ?: false

    fun waiting(person: Recipient): Boolean = sent(person) && deliveries[person.id]?.waiting == true
}

@Serializable
internal data class SendDraft(val picked: List<Recipient>, val query: String, val note: String, val spoiler: Boolean)

/** Restore only the recipients still checked whose delivery has not reached the outbox. */
internal fun SendToUiState.unsentDraft(): SendDraft? {
    if (start is SendStart.Destinations) return null

    val unsent = if (sending || done) emptyList() else picked.filterNot(::sent)

    return SendDraft(unsent, query, note, spoiler)
}

internal sealed interface SendToAction {
    /** The sheet opens on [item], or comes back after a rotation with its pick. */
    data class Open(val item: SendItem, val start: SendStart = SendStart.Grid, val draft: SendDraft? = null) :
        SendToAction

    /** The sheet closed: what it was sending goes on, and says how it ended in [SendToUiState.receipts]. */
    data object Close : SendToAction
    data class Search(val query: String) : SendToAction
    data object More : SendToAction
    data object RetryMore : SendToAction
    data object Retry : SendToAction
    data class Toggle(val person: Recipient) : SendToAction
    data class Note(val text: String) : SendToAction
    data object ToggleSpoiler : SendToAction
    data object Send : SendToAction

    /** The snackbar of the receipt [id] went away. */
    data class Acknowledge(val id: String) : SendToAction
}

/**
 * Before typing, the recent conversations then the people followed; while typing, the results. The people picked
 * elsewhere stay in sight at the start, so a search never hides a check, and a person picked shows as picked.
 */
internal fun SendToUiState.rows(): List<Recipient> {
    val listed = (if (query.isBlank()) merged(recents, people) else people).filterNot { it.id in closed }
    val shown = listed.mapTo(mutableSetOf()) { it.id }
    val picks = picked.associateBy { it.id }

    return picked.filterNot { it.id in shown } + listed.map { picks[it.id] ?: it }
}

private const val FACE_COUNT = 4

internal fun SendToUiState.faces() = rows().take(FACE_COUNT)

internal fun SendToUiState.started(start: SendStart, draft: SendDraft? = null): SendToUiState {
    val person = (start as? SendStart.Pick)?.person

    return copy(start = start, picked = draft?.picked ?: listOfNotNull(person), note = draft?.note.orEmpty(),
        spoiler = inheritedSpoiler || draft?.spoiler == true).withFreshPicks()
}

internal fun SendToUiState.reopened(item: SendItem?) =
    SendToUiState(item = item, recents = recents, people = people.takeIf { found.isBlank() }.orEmpty(),
        closed = closed, receipts = receipts)

/** The first letter keeps the faces shown whose name holds it: a friend is found before the server answers. */
internal fun SendToUiState.searching(query: String): SendToUiState {
    val kept = when {
        query.isBlank() == this.query.isBlank() -> people
        query.isBlank() -> emptyList()
        else -> merged(recents, people).filter { it.pseudo.contains(query.trim(), ignoreCase = true) }
    }

    return copy(query = query, people = kept, nextPage = NextPage(), loading = true, error = null)
}

/** The rows of another search would pass for the answer to this one. */
internal fun SendToUiState.searchFailed(reason: UiText) =
    copy(people = if (found == query) people else emptyList(), loading = false, error = reason)

/** A request just delivered turns pending. Its check must survive the change of reach. */
internal fun SendToUiState.withFreshPicks(): SendToUiState {
    val known = merged(recents, people).filter { it.reach != null }.associateBy { it.id }

    return copy(picked = picked.map { person ->
        known[person.id]?.takeUnless { sent(person) || sending }
            ?.let { it.copy(conversationId = it.conversationId ?: person.conversationId) } ?: person
    }.filter { sending || sent(it) || (it.enabled && it.id !in closed) })
}
