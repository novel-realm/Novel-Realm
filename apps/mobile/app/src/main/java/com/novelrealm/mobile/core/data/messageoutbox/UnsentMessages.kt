package com.novelrealm.mobile.core.data.messageoutbox

import com.novelrealm.client.model.DirectMemberResponse
import java.time.Instant
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/**
 * What the member has not sent yet in one conversation: the [draft] of its field, the [stash] an edit set aside, and
 * the messages on their way, the oldest first. None of them leaves while the conversation is [removing], until its
 * removal is undone or settled; the device does not keep that, so an app that dies in between loses no message.
 */
@Serializable
internal data class UnsentMessages(
    val draft: MessageDraft = MessageDraft(),
    val stash: MessageDraft? = null,
    val pending: List<PendingMessage> = emptyList(),
    val edits: Map<Long, MessageDraft> = emptyMap(),
    @Transient val removing: Boolean = false,
) {
    val next: PendingMessage? get() = pending.firstOrNull { !it.failed }?.takeUnless { removing }

    /** True while the server refuses one of them, which waits for the member. */
    val refused: Boolean get() = pending.any { it.failed }

    /** True while the server has yet to answer for one of them. */
    val leaving: Boolean get() = pending.any { it.leaving }

    val leavingKeys: Set<String> get() = pending.filterNot { it.failed }.mapTo(mutableSetOf()) { it.key }

    fun with(entries: List<PendingMessage>): UnsentMessages = copy(pending = pending + entries)

    fun without(keys: Set<String>): UnsentMessages = copy(pending = pending.filterNot { it.key in keys })

    /** The refused message [key] goes again, in its place. */
    fun retried(key: String): UnsentMessages = marked(key) { if (it.failed) it.postponed() else it }

    /** The [message] taken out comes back where it stood. */
    fun joinedBy(message: PendingMessage): UnsentMessages =
        copy(pending = (pending + message).sortedBy { Instant.parse(it.time) })

    /** The conversation is gone with what it held [before] its removal; what was written since goes on. */
    fun writtenSince(before: UnsentMessages): UnsentMessages {
        val untouched = draft == before.draft && stash == before.stash
        val field = if (untouched) copy(draft = MessageDraft(), stash = null) else this
        val remaining = edits.filter { (id, edit) -> before.edits[id] != edit }

        return field.without(before.pending.mapTo(mutableSetOf()) { it.key }).copy(removing = false, edits = remaining)
    }

    fun marked(key: String, change: (PendingMessage) -> PendingMessage): UnsentMessages =
        copy(pending = pending.map { if (it.key == key) change(it) else it })

    fun withoutEdit(): UnsentMessages = copy(draft = stash ?: MessageDraft(), stash = null)

    fun forgetEdit(id: Long): UnsentMessages = when {
        draft.editingId == id -> withoutEdit()
        id in edits -> copy(edits = edits - id)
        else -> this
    }

    /** The refused or waiting message [key] back in the field, unless something else is written there. */
    fun reworked(key: String): UnsentMessages {
        val unsent = pending.firstOrNull { it.key == key && !it.leaving }?.takeIf { draft.blank } ?: return this

        return without(setOf(key)).copy(draft = unsent.draft)
    }

    fun markedLeaving(change: (PendingMessage) -> PendingMessage): UnsentMessages =
        copy(pending = pending.map { if (it.failed) it else change(it) })

    /** The messages once the server settled the one under [key] as [outcome], null when it goes again later. */
    fun settled(key: String, outcome: SendOutcome?): UnsentMessages = when (outcome) {
        null -> markedLeaving(PendingMessage::postponed)
        is SendOutcome.Sent -> without(setOf(key))
        is SendOutcome.Refused -> heldBehindRequest(key, outcome) ?: copy(pending = pending.map {
            if (it.key == key || it.follows == key) it.refused(outcome.error) else it
        })
        is SendOutcome.Declined -> markedLeaving { it.refused(outcome.error) }
    }

    /** [peer] closed the conversation: nothing leaves on its own any more, and nothing names a profile now hidden. */
    fun closed(peer: DirectMemberResponse): UnsentMessages = copy(draft = draft.withoutProfile(peer),
        stash = stash?.withoutProfile(peer), edits = edits.mapValues { it.value.withoutProfile(peer) },
        pending = pending.map { it.refused().copy(draft = it.draft.withoutProfile(peer)) })
}

/** The words of [note], which cannot leave yet, in the field after those already there. */
private fun UnsentMessages.keeping(note: MessageDraft): UnsentMessages = copy(draft = draft.copy(
    text = if (draft.text.isBlank()) note.text else "${draft.text}\n${note.text}",
    spoiler = draft.spoiler || note.spoiler, reply = draft.reply ?: note.reply,
    mentions = (draft.mentions + note.mentions).distinctBy { it.id }.take(MENTION_LIMIT)))

/**
 * The words of the message [key] back in the field when the server holds them behind a request the phone did not know
 * of, such as in a conversation reopened offline. Null for any other refusal, or while the field holds an edit.
 */
private fun UnsentMessages.heldBehindRequest(key: String, refusal: SendOutcome.Refused): UnsentMessages? {
    val words = pending.firstOrNull { it.key == key }?.draft?.takeUnless { it.attached || draft.editingId != null }

    return words?.takeIf { refusal.awaitsAcceptance }?.let { without(setOf(key)).keeping(it) }
}

/** A message [account] had not sent, taken out of its conversation while its deletion can be undone. */
internal data class TakenMessage(val account: Long?, val conversationId: Long, val message: PendingMessage)

internal fun Map<Long, UnsentMessages>.of(conversationId: Long): UnsentMessages =
    this[conversationId] ?: UnsentMessages()
