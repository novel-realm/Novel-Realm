package com.novelrealm.mobile.feature.messages.thread

import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.client.model.DirectMessageResponse
import com.novelrealm.client.model.EventKind
import com.novelrealm.client.model.MessagingReach
import com.novelrealm.client.model.MessagingStreamResponse
import com.novelrealm.mobile.core.network.hasReason
import com.novelrealm.mobile.core.data.messagecache.CachedConversation
import com.novelrealm.mobile.core.data.messagecache.readOnly
import com.novelrealm.mobile.core.data.messages.ConversationRepository
import com.novelrealm.mobile.core.data.messages.MessageRepository
import com.novelrealm.mobile.core.data.messages.conversationUnavailable
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.dataOrNull
import com.novelrealm.mobile.feature.messages.chrome.wording
import com.novelrealm.mobile.feature.messages.conversation.ConversationNotice
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.feature.messages.conversation.ConversationUiState
import com.novelrealm.mobile.feature.messages.conversation.withheld
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val JUMP_PAGES = 5

internal data class ConversationAddress(val id: Long, val memberId: Long)

/** The history of the conversation: drawn from the device first, then refreshed, and older pages on demand. */
internal class ConversationHistory(private val updates: ConversationUpdates,
    private val chats: ConversationRepository, private val messages: MessageRepository,
    private val address: ConversationAddress) {
    private val reads = Mutex()
    private val cache = chats.currentCache

    /** Whether the last reading did not end: what it was to bring is still missing, and the next one reads it all. */
    private var behind = false

    /** The latest page kept on the device, so a known conversation draws before the network answers. */
    suspend fun cached() {
        if (address.id <= 0 || updates.snapshot().chat != null) return

        val page = cache?.conversation(address.id) ?: return
        updates.submit {
            if (it.chat != null) it else it.copy(chat = page.chat, messages = page.initialMessages(),
                before = page.before, loading = false)
        }
    }

    /**
     * Reads the conversation again: its newest page alone when it holds all that the [changes] of the stream name, and
     * every page the screen shows otherwise.
     */
    suspend fun refresh(changes: Set<MessagingStreamResponse> = emptySet()) = reads.withLock {
        val told = if (behind) emptySet() else changes
        behind = true

        val id = updates.snapshot().chat?.id ?: address.id
        val result = if (id > 0) chats.get(id) else chats.open(address.memberId)

        when (result) {
            is ApiResult.Success -> reload(result.data, told)
            is ApiResult.Error -> fail(result)
        }
    }

    private suspend fun reload(chat: DirectConversationResponse, changes: Set<MessagingStreamResponse>) {
        if (chat.readOnly) {
            updates.submit { current ->
                current.protectedBy(chat).copy(profile = null, common = null, reach = null, typing = false,
                    focusField = false)
            }
        }

        val oldest = updates.snapshot().messages.firstOrNull()?.id
        val rows = mutableListOf<DirectMessageResponse>()
        var before: Long? = null

        fun received() = CachedConversation(chat, rows.toList(), before, quoteMarksChecked = true,
            postAccessChecked = true)

        do {
            when (val page = messages.page(chat.id, before)) {
                is ApiResult.Error -> { pageFailed(received(), page); return }
                is ApiResult.Success -> {
                    rows.addAll(0, page.data.items)
                    before = page.data.beforeCursor
                }
            }
        } while (before != null && (rows.firstOrNull()?.id ?: 0) > (oldest ?: Long.MAX_VALUE) &&
            !updates.snapshot().goesOnFrom(rows, changes))

        val shown = updates.snapshot()
        val older = shown.messages.takeIf { before != null && shown.goesOnFrom(rows, changes) }.orEmpty()
            .takeWhile { it.id < rows.first().id }

        show(received(), older)
    }

    /** Shows the newest [read] over the [older] messages that stay, and keeps it on the device. */
    private suspend fun show(read: CachedConversation, older: List<DirectMessageResponse>) {
        val chat = read.chat
        val current = updates.snapshot()
        val previous = current.messages.filter { it.id in current.revealed }.associateBy { it.id }
        val revealed = previous.keys.toMutableSet()
        val visible = older + read.messages.map { row ->
            val prior = previous[row.id] ?: return@map row
            val open = if (row.sameRevision(prior) && row.withheld) {
                messages.get(chat.id, row.id, true).dataOrNull()?.takeIf { it.sameRevision(row) } ?: row
            } else row

            if (open.withheld || !open.sameRevision(prior)) revealed.remove(row.id)

            open
        }

        // A conversation the server just opened is no longer the one it refused to open.
        updates.submit { it.copy(chat = chat, messages = visible, loading = false, error = null,
            before = if (older.isEmpty()) read.before else it.before,
            reach = it.reach.takeIf { _ -> it.chat != null },
            revealed = revealed.intersect(visible.map { row -> row.id }.toSet())) }

        behind = false

        // A reveal belongs to this open conversation only. The next opening starts from the server's original page.
        cache?.saveConversation(read)
    }

    suspend fun reveal(messageId: Long) = reads.withLock {
        val snapshot = updates.snapshot()
        val chat = snapshot.chat ?: return@withLock
        val message = snapshot.messages.find { it.id == messageId } ?: return@withLock

        if (message.removed || messageId in snapshot.revealed) return@withLock

        if (!message.withheld) {
            updates.submit { it.copy(revealed = it.revealed + messageId) }

            return@withLock
        }

        when (val result = messages.get(chat.id, messageId, true)) {
            is ApiResult.Error -> updates.notify(ConversationNotice(result.wording()))
            is ApiResult.Success -> showRevealed(chat, message, result.data)
        }
    }

    private suspend fun showRevealed(chat: DirectConversationResponse, before: DirectMessageResponse,
        opened: DirectMessageResponse) {
        if (!opened.sameRevision(before) || opened.withheld) {
            reload(chat, changeTo(chat.id, before.id))

            return
        }

        updates.submit { current ->
            val rows = current.messages.map { if (it.id == opened.id) opened else it }

            current.copy(messages = rows, revealed = current.revealed + opened.id)
        }
    }

    suspend fun older(): Boolean = reads.withLock {
        val current = updates.snapshot()
        val chat = current.chat ?: return@withLock false
        val before = current.before ?: return@withLock false
        updates.submit { it.copy(loadingOlder = true, olderFailed = false) }

        when (val page = messages.page(chat.id, before)) {
            is ApiResult.Success -> {
                updates.submit {
                    it.copy(messages = (page.data.items + it.messages).distinctBy { row -> row.id },
                        before = page.data.beforeCursor, loadingOlder = false)
                }

                true
            }
            is ApiResult.Error -> {
                if (page.conversationUnavailable) pageFailed(CachedConversation(chat, emptyList()), page)
                else updates.submit { it.copy(loadingOlder = false, olderFailed = true) }

                false
            }
        }
    }

    /** Brings the message a reply quotes into the loaded history, a page at a time, up to five pages. */
    suspend fun reach(messageId: Long) {
        val loaded = { updates.snapshot().messages.any { it.id == messageId } }
        var pages = 0

        while (!loaded() && pages < JUMP_PAGES && older()) pages++

        if (loaded()) updates.submit { it.copy(jumpTo = messageId) }
        else updates.notify(ConversationNotice(UiText.Resource(R.string.messages_thread_too_old_message)))
    }

    private suspend fun pageFailed(read: CachedConversation, error: ApiResult.Error) {
        if (error.conversationUnavailable) chats.leave(read.chat.id, cache)
        else {
            val received = read.messages.associateBy { it.id }
            updates.submit { if (it.chat == null) it else it.protectedBy(read.chat, received) }

            if (received.isNotEmpty()) cache?.saveConversation(read)
        }

        fail(error)
    }

    private fun fail(error: ApiResult.Error) = updates.submit {
        when {
            error.hasReason("RECIPIENT_REFUSES_MESSAGES", HTTP_FORBIDDEN) && it.chat == null && address.id <= 0 ->
                it.copy(loading = false, reach = MessagingReach.CLOSED)
            error.code in setOf(HTTP_FORBIDDEN, HTTP_NOT_FOUND) -> ConversationUiState(error = error.wording(),
                loading = false)
            else -> it.copy(loading = false, loadingOlder = false, error = error.wording())
        }
    }
}

// Keep the scroll position on a partial refresh, applying every withdrawal and veil we already received.
private fun ConversationUiState.protectedBy(latest: DirectConversationResponse,
    received: Map<Long, DirectMessageResponse> = emptyMap()): ConversationUiState {
    val kept = CachedConversation(chat ?: latest, messages).refreshed(latest).messages
    val rows = kept.map { received[it.id] ?: it }
    val previous = messages.filter { it.id in revealed }.associateBy { it.id }
    val open = rows.filter { row -> !row.withheld && previous[row.id]?.let { row.sameRevision(it) } == true }

    return copy(chat = latest, messages = rows, revealed = open.mapTo(mutableSetOf()) { it.id })
}

/** What the member changed themself in [message], told as the stream tells the changes of the other member. */
internal fun changeTo(chat: Long, message: Long): Set<MessagingStreamResponse> =
    setOf(MessagingStreamResponse(chat, null, EventKind.UPDATED, message, null))

/**
 * Whether the [rows] just read, the newest, join those shown under them and hold every message the [changes] name: the
 * older ones then stand as they are. A reconnection or a change of the conversation itself tells of no message.
 */
private fun ConversationUiState.goesOnFrom(rows: List<DirectMessageResponse>,
    changes: Set<MessagingStreamResponse>): Boolean {
    val first = rows.firstOrNull()?.id ?: return false
    val held = changes.all { change ->
        change.kind == EventKind.RECEIPT || change.messageId?.let { it >= first } == true
    }

    // A message just sent shows before those that came ahead of it: the rows join only where the oldest one read shows.
    return changes.isNotEmpty() && held && messages.any { it.id == first }
}

private fun DirectMessageResponse.sameRevision(other: DirectMessageResponse): Boolean =
    !removed && id == other.id && editedAt == other.editedAt && spoiler == other.spoiler &&
        share?.spoiler == other.share?.spoiler && post?.spoiler == other.post?.spoiler &&
        post?.available == other.post?.available && post?.post?.updatedAt == other.post?.post?.updatedAt
