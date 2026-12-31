package com.novelrealm.mobile.core.data.messageoutbox

import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.mobile.core.data.communitybook.bookRefJson
import com.novelrealm.mobile.core.data.composer.LocalDraftStore
import com.novelrealm.mobile.core.data.composer.decoded
import com.novelrealm.mobile.core.data.composer.write
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonObject

private const val FILE_NAME = "messages.json"

/** What a draft keeps when the rest of it no longer reads: its text, spoiler mark and edit target. */
private val WORDS = setOf("text", "editingId", "spoiler")

/**
 * The unsent messages of each account on this device, beside its other drafts: out of the backups, and erased with
 * them. They are written off the thread that types, in order; what a write still owes the disk is read from memory.
 */
internal class MessageOutboxStore(private val drafts: LocalDraftStore, private val account: () -> Long?) {
    private val serializer = MapSerializer(Long.serializer(), UnsentMessages.serializer())
    private val kept = MapSerializer(Long.serializer(), KeptMessages.serializer())
    private val unwritten = ConcurrentHashMap<Long, Map<Long, UnsentMessages>>()

    fun owner(): Long? = account()

    /** A failed save can leave the only copy here after the draft folder has gone. */
    fun forget(owner: Long) {
        unwritten.remove(owner)
    }

    fun load(owner: Long?): Map<Long, UnsentMessages> {
        val account = owner ?: return emptyMap()

        return unwritten[account] ?: drafts.stored(account, FILE_NAME)?.let(::read).orEmpty()
    }

    fun waitingCards(owner: Long) = load(owner).values.flatMap { messages ->
        listOfNotNull(messages.draft.print, messages.stash?.print) + messages.pending.mapNotNull { it.draft.print }
    }

    fun save(owner: Long, unsent: Map<Long, UnsentMessages>): Deferred<Boolean?> {
        unwritten[owner] = unsent

        return drafts.enqueue(owner) { folder ->
            val latest = unwritten[owner] ?: return@enqueue true
            val written = write(File(folder, FILE_NAME), bookRefJson.encodeToString(serializer, latest))

            if (written) unwritten.remove(owner, latest)

            written
        }
    }

    private fun read(text: String): Map<Long, UnsentMessages> =
        decoded { bookRefJson.decodeFromString(kept, text) }.orEmpty().mapValues { (_, unsent) ->
            UnsentMessages(unsent.draft?.let(::draft) ?: MessageDraft(), unsent.stash?.let(::draft),
                unsent.pending.mapNotNull(::message),
                unsent.edits.mapValues { draft(it.value) }.filter { (id, edit) -> id == edit.editingId })
        }

    private fun draft(kept: JsonObject): MessageDraft = decode(MessageDraft.serializer(), kept)
        ?: decode(MessageDraft.serializer(), kept.words()) ?: MessageDraft()

    /** One left with its words alone is no longer what the member sent: it stops, for them to send or correct it. */
    private fun message(kept: JsonObject): PendingMessage? {
        val words = (kept["draft"] as? JsonObject)?.words() ?: return null

        return decode(PendingMessage.serializer(), kept)
            ?: decode(PendingMessage.serializer(), JsonObject(kept + ("draft" to words)))?.refused()
    }

    private fun <T> decode(serializer: KSerializer<T>, kept: JsonObject): T? =
        decoded { bookRefJson.decodeFromJsonElement(serializer, kept) }
}

/**
 * What the account signed in has not sent, by the id of the conversation, kept in [store] at each change. The outbox
 * changes it under its lock.
 */
internal class AccountMessages(private val store: MessageOutboxStore) {
    private val state = MutableStateFlow(emptyMap<Long, UnsentMessages>())
    @Volatile
    private var writing: Deferred<Boolean?>? = null
    val unsent: StateFlow<Map<Long, UnsentMessages>> = state.asStateFlow()

    var owner: Long? = null
        private set

    /** The account of the session, which [open] has yet to follow when it is not [owner]. */
    val signedIn: Long? get() = store.owner()

    val waiting: Boolean get() = state.value.values.any { it.next != null }

    init {
        open(signedIn)
    }

    fun of(conversationId: Long): UnsentMessages = state.value.of(conversationId)

    /** A message on its way when the process or the session ended may have arrived: it waits, to go again. */
    fun open(account: Long?) {
        owner = account
        writing = null
        state.value = store.load(account)
            .mapValues { (_, unsent) -> unsent.copy(removing = false).markedLeaving(PendingMessage::postponed) }
            .filterValues { it != UnsentMessages() }
    }

    fun change(conversationId: Long, change: (UnsentMessages) -> UnsentMessages) {
        val before = state.value
        val unsent = change(before.of(conversationId))
        val after = if (unsent == UnsentMessages()) before - conversationId else before + (conversationId to unsent)

        if (after != before) replace(after)
    }

    /** Move the first messages in one snapshot so a restart sees either address with the same keys. */
    fun opened(address: Long, conversationId: Long, closed: DirectMemberResponse?) {
        val conversation = of(conversationId).with(of(address).pending)
        val moved = if (closed == null) conversation else conversation.closed(closed)

        replace(state.value - address + (conversationId to moved))
    }

    private fun replace(after: Map<Long, UnsentMessages>) {
        writing = owner?.let { store.save(it, after) }
        state.value = after
    }

    /** The server may accept a message even if the process dies before its answer. Its key must survive first. */
    suspend fun saved(): Boolean = writing?.await() == true
}

/**
 * [UnsentMessages] as the disk holds them, each draft still to decode: its card, its reply and its mentions have the
 * shape the API gave them, which a later version of the app may no longer read. One such draft costs no other.
 */
@Serializable
private data class KeptMessages(val draft: JsonObject? = null, val stash: JsonObject? = null,
    val pending: List<JsonObject> = emptyList(), val edits: Map<Long, JsonObject> = emptyMap())

private fun JsonObject.words() = JsonObject(filterKeys { it in WORDS })
