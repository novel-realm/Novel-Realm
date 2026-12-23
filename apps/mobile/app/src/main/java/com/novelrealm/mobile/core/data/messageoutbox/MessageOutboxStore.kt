package com.novelrealm.mobile.core.data.messageoutbox

import com.novelrealm.mobile.core.data.composer.LocalDraftStore
import com.novelrealm.mobile.core.data.composer.decoded
import com.novelrealm.mobile.core.data.composer.write
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

private const val FILE_NAME = "messages.json"

/** What a draft keeps when the rest of it no longer reads: its text, and the message it edits. */
private val WORDS = setOf("text", "editingId")

/**
 * The unsent messages of each account on this device, beside its other drafts: out of the backups, and erased with
 * them. They are written off the thread that types, in order; what a write still owes the disk is read from memory.
 */
internal class MessageOutboxStore(private val drafts: LocalDraftStore, private val account: () -> Long?) {
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = MapSerializer(Long.serializer(), UnsentMessages.serializer())
    private val kept = MapSerializer(Long.serializer(), KeptMessages.serializer())
    private val unwritten = ConcurrentHashMap<Long, Map<Long, UnsentMessages>>()

    fun owner(): Long? = account()

    fun load(owner: Long?): Map<Long, UnsentMessages> {
        val account = owner ?: return emptyMap()

        return unwritten[account] ?: drafts.stored(account, FILE_NAME)?.let(::read).orEmpty()
    }

    fun save(owner: Long, unsent: Map<Long, UnsentMessages>) {
        unwritten[owner] = unsent
        drafts.enqueue(owner) { folder ->
            unwritten[owner]?.let { latest ->
                if (write(File(folder, FILE_NAME), json.encodeToString(serializer, latest))) {
                    unwritten.remove(owner, latest)
                }
            }
        }
    }

    private fun read(text: String): Map<Long, UnsentMessages> =
        decoded { json.decodeFromString(kept, text) }.orEmpty().mapValues { (_, unsent) ->
            UnsentMessages(unsent.draft?.let(::draft) ?: MessageDraft(), unsent.stash?.let(::draft),
                unsent.pending.mapNotNull(::message))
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
        decoded { json.decodeFromJsonElement(serializer, kept) }
}

/**
 * What the account signed in has not sent, by the id of the conversation, kept in [store] at each change. The outbox
 * changes it under its lock.
 */
internal class AccountMessages(private val store: MessageOutboxStore) {
    private val state = MutableStateFlow(emptyMap<Long, UnsentMessages>())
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
        state.value = store.load(account)
            .mapValues { (_, unsent) -> unsent.copy(removing = false).markedLeaving(PendingMessage::postponed) }
            .filterValues { it != UnsentMessages() }
    }

    fun change(conversationId: Long, change: (UnsentMessages) -> UnsentMessages) {
        val before = state.value
        val unsent = change(before.of(conversationId))
        val after = if (unsent == UnsentMessages()) before - conversationId else before + (conversationId to unsent)

        if (after == before) return

        state.value = after
        owner?.let { store.save(it, after) }
    }
}

/**
 * [UnsentMessages] as the disk holds them, each draft still to decode: its card, its reply and its mentions have the
 * shape the API gave them, which a later version of the app may no longer read. One such draft costs no other.
 */
@Serializable
private data class KeptMessages(val draft: JsonObject? = null, val stash: JsonObject? = null,
    val pending: List<JsonObject> = emptyList())

private fun JsonObject.words() = JsonObject(filterKeys { it in WORDS })
