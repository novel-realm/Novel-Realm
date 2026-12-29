package com.novelrealm.mobile.core.ui.sendto

import com.novelrealm.client.model.MessagingCandidateResponse
import com.novelrealm.client.model.MessagingReach
import kotlinx.serialization.Serializable

/** A cached conversation can be available before the server answers with [reach]. */
@Serializable
internal data class Recipient(val id: Long, val pseudo: String, val avatarUrl: String?,
    val conversationId: Long? = null, val reach: MessagingReach? = null) {
    val enabled get() = reach != MessagingReach.CLOSED && !pending
    val pending get() = reach == MessagingReach.PENDING
    val request get() = reach == MessagingReach.REQUEST
}

internal fun MessagingCandidateResponse.recipient() = Recipient(member.id, member.pseudo, member.avatarUrl,
    conversationId, reach)

/** Keep the order and id of each conversation, including any refusal already known on the phone. */
internal fun merged(found: List<Recipient>, people: List<Recipient>): List<Recipient> {
    val byId = people.associateBy { it.id }
    val first = found.map { chat ->
        val known = byId[chat.id]?.takeIf { chat.enabled && it.reach != null }

        known?.copy(conversationId = chat.conversationId ?: known.conversationId) ?: chat
    }

    return (first + people).distinctBy { it.id }
}
