package com.novelrealm.mobile.core.data.messagecache

import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.DirectMessageResponse
import com.novelrealm.client.model.MessageKind
import com.novelrealm.client.model.MessagePostResponse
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
    val before: Long? = null, val quoteMarksChecked: Boolean = false, val postAccessChecked: Boolean = false) {
    /** Older inboxes could record a block without removing the shared post from the cached history. */
    fun initialMessages(): List<DirectMessageResponse> {
        val rows = if (chat.readOnly && !postAccessChecked) messages.withoutProfile(chat.member) else messages

        return if (quoteMarksChecked) rows else rows.map { message ->
            val share = message.share

            // A cache without quote marks could lose the mark of a withdrawn quote.
            if (message.senderId == chat.member.id && share?.quoteText != null) {
                message.copy(share = share.copy(spoiler = true))
            } else message
        }
    }

    /** The preview can change while the thread is closed. Keep full cards on receipt and reaction changes. */
    internal fun refreshed(latest: DirectConversationResponse): CachedConversation {
        val closed = latest.readOnly && (!chat.readOnly || latest.member.deleted != chat.member.deleted)
        val kept = if (closed) messages.withoutProfile(latest.member) else messages
        val last = latest.lastMessage
        val previous = chat.lastMessage

        val rows = when {
            last == previous -> kept
            last == null -> emptyList()
            last == previous?.copy(status = last.status, reactions = last.reactions) -> kept.map { row ->
                if (row.id == last.id) row.copy(status = last.status, reactions = last.reactions) else row
            }
            else -> kept.withPreview(last)
        }

        return copy(chat = latest, messages = rows)
    }

    // A reply can be the first evidence that its original was withdrawn or veiled.
    private fun List<DirectMessageResponse>.withPreview(last: DirectMessageResponse): List<DirectMessageResponse> {
        val hiddenReply = last.reply?.takeIf { it.removed || it.spoilerHidden }

        return takeWhile { it.id <= last.id }.map { row ->
            when {
                row.id == last.id -> last
                hiddenReply == null -> row
                row.id == hiddenReply.id -> row.redacted(hiddenReply.removed)
                row.reply?.id == hiddenReply.id -> row.copy(reply = hiddenReply)
                else -> row
            }
        }
    }

    private fun DirectMessageResponse.redacted(removed: Boolean) = copy(
        removed = removed, text = null, mentions = emptyList(), gifUrl = null, gifPreviewUrl = null, gifId = null,
        reply = reply.takeUnless { removed }, reactions = if (removed) emptyList() else reactions,
        spoilerHidden = !removed,
        spoiler = !removed && (spoiler || kind == MessageKind.TEXT || kind == MessageKind.GIF),
        share = if (removed) null else share?.copy(spoilerHidden = true, chapterTitle = null, chapterRef = null,
            chapterId = null, quoteId = null, quoteText = null, blockIndex = null, card = null),
        post = if (removed) null else post?.copy(spoilerHidden = true, excerpt = null, thumbnailUrl = null,
            post = null),
    )
}

/**
 * Whether the viewer can only read, hide and report: the other member left, or blocked them. An entry the device kept
 * before `closed` existed says it by the deleted account alone.
 */
internal val DirectConversationResponse.readOnly: Boolean get() = closed || member.deleted

private fun unavailable(postId: Long, spoiler: Boolean = false, hidden: Boolean = false) =
    MessagePostResponse(postId = postId, available = false, author = null, excerpt = null, bookTitle = null,
        thumbnailUrl = null, spoiler = spoiler, spoilerHidden = hidden)

internal fun MessagePostResponse.withoutProfile(member: DirectMemberResponse): MessagePostResponse =
    if (author?.id == member.id || post?.author?.id == member.id) unavailable(postId, spoiler, spoilerHidden) else this

private fun DirectMessageResponse.withoutProfile(member: DirectMemberResponse): DirectMessageResponse {
    val revoked = share?.takeIf { it.quoteAuthor?.id == member.id }?.quotePostId
    val remaining = revoked?.let { unavailable(it) } ?: post?.withoutProfile(member)
    val lost = revoked != null || post?.available == true && remaining?.available == false
    val hide = lost && senderId == member.id && text != null

    return copy(post = remaining, share = share.takeIf { revoked == null }, text = text.takeUnless { hide },
        spoilerHidden = hide || spoilerHidden,
        mentions = if (hide) emptyList() else mentions.filterNot { it.id == member.id })
}

// A reply may quote a post older than the cached page. Its source cannot be checked until the history reloads.
internal fun List<DirectMessageResponse>.withoutProfile(member: DirectMemberResponse): List<DirectMessageResponse> {
    val stripped = map { it.withoutProfile(member) }
    val lostCards = stripped.filter { it.kind == MessageKind.QUOTE && it.post?.available == false }.map { it.id }
    val available = stripped.filter { it.post?.available == true }.mapTo(mutableSetOf()) { it.id }

    return stripped.map { message ->
        val reply = message.reply?.takeIf { it.senderId == member.id } ?: return@map message

        if (reply.kind == MessageKind.POST && reply.id !in available || reply.id in lostCards) {
            message.copy(reply = reply.copy(excerpt = null, spoilerHidden = true))
        } else message
    }
}

/**
 * The messages of the signed-in member kept on the device, one folder per account so another account never reads
 * them: the inbox, and the latest page of the conversations opened most recently.
 */
class MessagingCacheStore(private val root: File, private val account: () -> Long?, private val json: Json,
    private val dispatcher: CoroutineDispatcher) {

    /** Bind the cache before a request can suspend. A late answer must never select a new account's folder. */
    internal fun forAccount(): MessagingCacheStore {
        val owner = account()

        return MessagingCacheStore(root, { owner?.takeIf { it == account() } }, json, dispatcher)
    }

    internal val active get() = account() != null

    suspend fun inbox(): CachedInbox? = inAccount { json.read<CachedInbox>(File(it, INBOX)) }

    suspend fun saveInbox(inbox: CachedInbox) {
        inAccount { write(it, INBOX, json.encodeToString(CachedInbox.serializer(), inbox)) }
    }

    suspend fun conversation(id: Long): CachedConversation? =
        inAccount { json.read<CachedConversation>(File(it, "$CONVERSATION$id.json")) }

    suspend fun saveConversation(page: CachedConversation) {
        inAccount { directory ->
            val kept = page.copy(messages = page.messages.takeLast(KEPT_MESSAGES))
            val text = json.encodeToString(CachedConversation.serializer(), kept)

            write(directory, "$CONVERSATION${page.chat.id}.json", text)
            trimConversations(directory)
        }
    }

    /** Either screen can learn of a withdrawal, a new veil or a closed conversation before the other one. */
    suspend fun refreshPreviews(rows: List<DirectConversationResponse>) {
        val latest = rows.associateBy { it.id }

        if (latest.isEmpty()) return

        inAccount { directory ->
            val inbox = json.read<CachedInbox>(File(directory, INBOX))

            if (inbox != null && inbox.rows.any { it.id in latest && latest[it.id] != it }) {
                val updated = inbox.copy(rows = inbox.rows.map { latest[it.id] ?: it })
                write(directory, INBOX, json.encodeToString(CachedInbox.serializer(), updated))
            }

            for ((id, chat) in latest) {
                val name = "$CONVERSATION$id.json"
                val page = json.read<CachedConversation>(File(directory, name)) ?: continue

                if (chat != page.chat) {
                    val updated = page.refreshed(chat)
                    write(directory, name, json.encodeToString(CachedConversation.serializer(), updated))
                }
            }
        }
    }

    /** The conversation [id] left the lists of the member: the next cold start no longer draws it. */
    suspend fun dropConversation(id: Long) {
        inAccount { directory ->
            val inbox = json.read<CachedInbox>(File(directory, INBOX))

            if (inbox != null && inbox.rows.any { it.id == id }) {
                val kept = inbox.copy(rows = inbox.rows.filterNot { it.id == id })
                write(directory, INBOX, json.encodeToString(CachedInbox.serializer(), kept))
            }

            File(directory, "$CONVERSATION$id.json").delete()
        }
    }

    /** Deletes what the device keeps of the messages of [accountId]. */
    suspend fun forget(accountId: Long) {
        withContext(dispatcher) { synchronized(root) { File(root, accountId.toString()).deleteRecursively() } }
    }

    private fun folder(): File? = account()?.let { File(root, it.toString()) }

    private suspend fun <T> inAccount(operation: (File) -> T): T? {
        val directory = folder() ?: return null
        // All account-bound views share the root. A refresh must not race a write or the erasure of the account.
        val result = withContext(dispatcher) {
            synchronized(root) { if (directory == folder()) operation(directory) else null }
        }

        return result.takeIf { directory == folder() }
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
