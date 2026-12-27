package com.novelrealm.mobile.core.data.messages

import com.novelrealm.client.api.DirectConversationApi
import com.novelrealm.client.api.DirectConversationApi.FilterConversations
import com.novelrealm.client.model.CursorPageResponseDirectConversationResponse
import com.novelrealm.client.model.DirectConversationRequest
import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.client.model.PreferencesRequest
import com.novelrealm.client.model.ReceiptRequest
import com.novelrealm.client.model.TypingRequest
import com.novelrealm.mobile.core.data.library.toggle.BookLibrary
import com.novelrealm.mobile.core.data.messagecache.MessagingCacheStore
import com.novelrealm.mobile.core.data.messageoutbox.MessageOutboxRepository
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.safeApiCall
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** The same recipients, outbox and library actions serve the conversation and the send sheet. */
internal class ConversationServices(
    val directory: MessageDirectoryRepository,
    val conversations: ConversationRepository,
    val outbox: MessageOutboxRepository,
    val library: BookLibrary.Factory? = null,
)

/** A list of conversations of the server: [Unread] holds those of the [Inbox] with a message to read. */
enum class Mailbox { Inbox, Unread, Requests, Archived }

/** The inbox and the conversations the device kept, drawn before the server answers again. */
interface ConversationCache {
    val currentCache: MessagingCacheStore?

    /** The conversations the member deleted or refused, once the server did so: they leave every list at once. */
    val leftConversations: SharedFlow<Long>

    suspend fun leave(id: Long, cache: MessagingCacheStore? = currentCache)
}

class ConversationRepository(private val api: DirectConversationApi, cache: MessagingCacheStore? = null) :
    ConversationCache by KeptConversations(cache) {
    private val readChanges = MutableSharedFlow<Long>(extraBufferCapacity = 1)
    val readConversations = readChanges.asSharedFlow()

    suspend fun alerts(after: Long) = safeApiCall { api.alerts(after) }

    suspend fun list(folder: Mailbox, query: String = "", cursor: String? = null, limit: Int? = null) = safeApiCall {
        val cache = currentCache
        val filter = when (folder) {
            Mailbox.Inbox -> FilterConversations.INBOX
            Mailbox.Unread -> FilterConversations.UNREAD
            Mailbox.Requests -> FilterConversations.REQUESTS
            Mailbox.Archived -> FilterConversations.ARCHIVED
        }

        api.conversations(filter, query, cursor, limit).also { cache?.refreshPreviews(it.items) }
    }

    /**
     * The first [depth] pages of [folder] read again as one page, so that a refresh keeps the conversations the member
     * had already scrolled to; it stops early at the end of the list.
     */
    suspend fun firstPages(folder: Mailbox, query: String, depth: Int):
        ApiResult<CursorPageResponseDirectConversationResponse> {
        val rows = mutableListOf<DirectConversationResponse>()
        var cursor: String? = null
        var read = 0

        do {
            when (val result = list(folder, query, cursor)) {
                is ApiResult.Error -> return result
                is ApiResult.Success -> {
                    rows += result.data.items
                    cursor = result.data.nextCursor
                    read++
                }
            }
        } while (cursor != null && read < depth)

        return ApiResult.Success(CursorPageResponseDirectConversationResponse(items = rows.distinctBy { it.id },
            nextCursor = cursor))
    }

    suspend fun open(memberId: Long) = safeApiCall { api.callOpen(DirectConversationRequest(memberId)) }

    suspend fun get(id: Long): ApiResult<DirectConversationResponse> {
        val cache = currentCache

        return safeApiCall { api.conversation(id) }.also { result ->
            when (result) {
                is ApiResult.Success -> cache?.refreshPreviews(listOf(result.data))
                is ApiResult.Error -> if (result.conversationUnavailable) leave(id, cache)
            }
        }
    }

    suspend fun update(id: Long, change: PreferencesRequest) = safeApiCall { api.update(id, change) }

    suspend fun decide(id: Long, accept: Boolean) = safeApiCall {
        val cache = currentCache

        if (accept) api.accept(id) else api.decline(id).also { leave(id, cache) }
    }

    suspend fun typing(id: Long, active: Boolean) = safeApiCall { api.typing(id, TypingRequest(active)) }

    suspend fun read(id: Long, messageId: Long) = safeApiCall {
        api.read(id, ReceiptRequest(messageId))
    }.also { if (it is ApiResult.Success) readChanges.emit(id) }

    suspend fun delivered(id: Long, messageId: Long) = safeApiCall { api.delivered(id, ReceiptRequest(messageId)) }

    /** Hides the conversation from the viewer's lists until a new message arrives; the other member keeps it. */
    suspend fun delete(id: Long) = safeApiCall {
        val cache = currentCache

        api.delete(id).also { leave(id, cache) }
    }
}

/** Only a refusal of a whole conversation or page establishes loss of access. A single message can disappear. */
internal val ApiResult.Error.conversationUnavailable get() = reason == "CONVERSATION_UNAVAILABLE"

private class KeptConversations(private val store: MessagingCacheStore?) : ConversationCache {
    private val departures = MutableSharedFlow<Long>(extraBufferCapacity = 1)
    override val currentCache get() = store?.forAccount()
    override val leftConversations = departures.asSharedFlow()

    override suspend fun leave(id: Long, cache: MessagingCacheStore?) {
        cache?.dropConversation(id)

        if (cache?.active != false) departures.emit(id)
    }
}
