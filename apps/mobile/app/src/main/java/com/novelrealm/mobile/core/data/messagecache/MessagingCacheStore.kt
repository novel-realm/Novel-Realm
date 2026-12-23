package com.novelrealm.mobile.core.data.messagecache

import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.DirectMessageResponse
import com.novelrealm.client.model.UnreadResponse
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

private const val KEPT_MESSAGES = 30
private const val KEPT_CONVERSATIONS = 20
private const val INBOX = "inbox.json"
private const val CONVERSATION = "conversation-"

/** The first page of the inbox as it last loaded, so the list draws before the network answers. */
@Serializable
data class CachedInbox(val rows: List<DirectConversationResponse>, val next: String? = null,
    val unread: UnreadResponse? = null)

/** A conversation and its latest messages as they last loaded. */
@Serializable
data class CachedConversation(val chat: DirectConversationResponse, val messages: List<DirectMessageResponse>,
    val before: Long? = null, val quoteMarksChecked: Boolean = false) {
    /** Older caches could lose a received quote's mark on withdrawal. Keep a local veil until the first refresh. */
    fun initialMessages(): List<DirectMessageResponse> = if (quoteMarksChecked) messages else messages.map { message ->
        val share = message.share

        if (message.senderId == chat.member.id && share?.quoteText != null) {
            message.copy(share = share.copy(spoiler = true))
        } else message
    }
}

/**
 * Whether the viewer can only read, hide and report: the other member left, or blocked them. An entry the device kept
 * before `closed` existed says it by the deleted account alone.
 */
internal val DirectConversationResponse.readOnly: Boolean get() = closed || member.deleted

/** Whether this read-only conversation says more than its [kept] copy: its closure, or a deletion that came after. */
private fun DirectConversationResponse.supersedes(kept: DirectConversationResponse): Boolean =
    !kept.readOnly || member.deleted != kept.member.deleted

/** Leave the words intact and drop links to a member whose profile the viewer can no longer open. */
internal fun DirectMessageResponse.withoutProfile(member: DirectMemberResponse): DirectMessageResponse = copy(
    mentions = mentions.filterNot { it.id == member.id },
    post = post?.let { if (it.author?.id == member.id) it.copy(author = member) else it },
)

/**
 * The messages of the signed-in member kept on the device, one folder per account so another account never reads
 * them: the inbox, and the latest page of the conversations opened most recently.
 */
class MessagingCacheStore(private val root: File, private val account: () -> Long?, private val json: Json,
    private val dispatcher: CoroutineDispatcher) {

    suspend fun inbox(): CachedInbox? = read(INBOX)

    suspend fun saveInbox(inbox: CachedInbox) = write(INBOX, json.encodeToString(CachedInbox.serializer(), inbox))

    suspend fun conversation(id: Long): CachedConversation? = read("$CONVERSATION$id.json")

    suspend fun saveConversation(page: CachedConversation) {
        val kept = page.copy(messages = page.messages.takeLast(KEPT_MESSAGES))
        write("$CONVERSATION${page.chat.id}.json", json.encodeToString(CachedConversation.serializer(), kept))
        withContext(dispatcher) { folder()?.let(::trimConversations) }
    }

    /** A mailbox refresh can learn of a closure before the cached conversation itself is reopened, and vice versa. */
    suspend fun refreshReadOnly(rows: List<DirectConversationResponse>) {
        val latest = rows.filter { it.readOnly }.associateBy { it.id }

        if (latest.isEmpty()) return

        withContext(dispatcher) {
            val directory = folder() ?: return@withContext
            val inbox = json.read<CachedInbox>(File(directory, INBOX))

            if (inbox != null && inbox.rows.any { latest[it.id]?.supersedes(it) == true }) {
                val updated = inbox.copy(rows = inbox.rows.map { latest[it.id] ?: it })
                write(directory, INBOX, json.encodeToString(CachedInbox.serializer(), updated))
            }

            for ((id, chat) in latest) {
                val name = "$CONVERSATION$id.json"
                val page = json.read<CachedConversation>(File(directory, name)) ?: continue

                if (chat.supersedes(page.chat)) {
                    val messages = page.messages.map { it.withoutProfile(chat.member) }
                    val updated = page.copy(chat = chat, messages = messages)
                    write(directory, name, json.encodeToString(CachedConversation.serializer(), updated))
                }
            }
        }
    }

    /** The conversation [id] left the lists of the member: the next cold start no longer draws it. */
    suspend fun dropConversation(id: Long) {
        inbox()?.takeIf { kept -> kept.rows.any { it.id == id } }
            ?.let { kept -> saveInbox(kept.copy(rows = kept.rows.filterNot { it.id == id })) }

        withContext(dispatcher) { folder()?.let { File(it, "$CONVERSATION$id.json").delete() } }
    }

    /** Deletes what the device keeps of the messages of [accountId]. */
    suspend fun forget(accountId: Long) {
        withContext(dispatcher) { File(root, accountId.toString()).deleteRecursively() }
    }

    private fun folder(): File? = account()?.let { File(root, it.toString()) }

    private suspend inline fun <reified T> read(name: String): T? = withContext(dispatcher) {
        folder()?.let { json.read<T>(File(it, name)) }
    }

    private suspend fun write(name: String, text: String) = withContext(dispatcher) {
        folder()?.let { write(it, name, text) }
    }

    private fun write(directory: File, name: String, text: String) {
        if (directory != folder()) return

        try {
            directory.mkdirs()
            File(directory, name).writeText(text)
        } catch (_: IOException) {
            // A cache that cannot be written only costs the next cold start its instant list.
        }
    }
}

private inline fun <reified T> Json.read(file: File): T? = try {
    if (file.isFile) decodeFromString<T>(file.readText()) else null
} catch (_: IOException) {
    null
} catch (_: SerializationException) {
    null
}

private fun trimConversations(folder: File) {
    val pages = folder.listFiles { file -> file.name.startsWith(CONVERSATION) }.orEmpty()

    pages.sortedByDescending { it.lastModified() }.drop(KEPT_CONVERSATIONS).forEach { it.delete() }
}
