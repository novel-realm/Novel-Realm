package com.novelrealm.mobile.core.data.notification

import com.novelrealm.client.api.NotificationApi
import com.novelrealm.client.model.NotificationReadResponse
import com.novelrealm.client.model.SocialNoticeResponse
import com.novelrealm.client.model.SourceKind
import com.novelrealm.mobile.core.data.inbox.InboxUnreadRepository
import com.novelrealm.mobile.core.data.session.SessionScoped
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.dataOrNull
import com.novelrealm.mobile.core.network.safeApiCall
import java.net.HttpURLConnection.HTTP_UNAUTHORIZED
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The size of a page of the catch-up, which reads pages until one comes back shorter. */
const val CATCH_UP_PAGE_SIZE = 20

/** How long a count answers the checks of the bell, which every tab switch and every return to the shell makes. */
private val CHECK_INTERVAL_NANOS = TimeUnit.SECONDS.toNanos(5)

internal data class PostReplyAlert(val postId: Long, val replyId: Long)

class NotificationRepository(
    private val notificationApi: NotificationApi,
    private val inbox: InboxUnreadRepository,
    now: () -> Long = System::nanoTime,
) : SessionScoped {

    private val reads = NotificationReads(now, inbox::count)
    val unread = reads.unread
    val changes = reads.changes
    val localReads = reads.localReads
    internal val postReplies = MutableSharedFlow<PostReplyAlert>()

    val tapped = TappedNotices()

    /**
     * The unread notifications that came, or grew, after [after], the oldest first: one page of what the catch-up
     * shows, the next one asked from the seq of the last.
     */
    suspend fun unreadAfter(after: Long): ApiResult<List<SocialNoticeResponse>> = safeApiCall {
        inbox.api.alerts(after, CATCH_UP_PAGE_SIZE)
    }

    /** The newest notifications of the user, at most [count] of them. */
    suspend fun newest(count: Int, unreadOnly: Boolean = false): ApiResult<List<SocialNoticeResponse>> = safeApiCall {
        inbox.page(unreadOnly, null, count).items
    }

    /**
     * The badge, as a check: a count sent less than a few seconds before, or still on its way, answers it. A change the
     * app hears of, a push or a read, goes through [refresh] or the writes, which always ask the server again.
     */
    suspend fun unreadCount(): ApiResult<Long> = reads.refreshCount(maxAge = CHECK_INTERVAL_NANOS)

    suspend fun activeAlerts(ids: List<String>) = safeApiCall { inbox.api.activeAlerts(ids) }

    suspend fun target(id: String) = safeApiCall { inbox.api.noticeTarget(id) }

    /** Null marks the whole inbox. A partial mark keeps the current badge until the server answers. */
    suspend fun mark(keys: List<String>?, read: Boolean) = reads.write({ if (keys == null) 0L else it }) {
        if (read) inbox.acknowledge(keys) else inbox.markUnread(keys.orEmpty())
    }

    suspend fun readTarget(kind: String, id: Long) = reads.write({ it }) { inbox.api.readTarget(kind, id) }

    /** Sent once a session for each comment, until a new notification may concern it again. */
    suspend fun markCommentRead(kind: SourceKind, id: Long) = reads.readOnce(kind to id) {
        inbox.readTarget {
            notificationApi.markCommentRead(kind, id)
        }
    }

    suspend fun refresh(localRead: Boolean = false) = reads.refresh(localRead)

    /**
     * The server says the bell changed: the live stream with the badge, which then needs no request, a push without
     * [count], which is asked. Whether the lines changed too, elsewhere: both also echo what this app just wrote, which
     * it already shows.
     */
    suspend fun heard(count: Long? = null): Boolean = reads.heard(count)

    override fun onSessionEnded() = reads.onSessionEnded()
}

/** The notices a tap is opening, which show read before the server knows, and unread again if they cannot open. */
class TappedNotices {
    private val opening = MutableStateFlow(emptySet<String>())
    val keys = opening.asStateFlow()

    fun opening(ids: Set<String>) = opening.update { it + ids }

    fun opened(ids: Set<String>) = opening.update { it - ids }
}

/**
 * A write of this app comes back once by the live stream and once by a push. The next change is someone else's, even
 * with the same count: a heart taken back beside another leaves its line unread.
 */
private class WriteEchoes(private val now: () -> Long) {
    @Volatile private var stream: Long? = null
    @Volatile private var push: Long? = null

    fun expect() {
        stream = now()
        push = stream
    }

    fun take(byStream: Boolean): Boolean {
        val writtenAt = if (byStream) stream else push

        if (byStream) stream = null else push = null

        return writtenAt != null && now() - writtenAt < CHECK_INTERVAL_NANOS
    }

    fun forget() {
        stream = null
        push = null
    }
}

private class NotificationReads(private val now: () -> Long, private val fetchCount: suspend () -> Long) {
    private val badge = MutableStateFlow(0L)
    val unread = badge.asStateFlow()

    private val revision = MutableStateFlow(0L)
    val changes = revision.asStateFlow()

    private val localRevision = MutableStateFlow(0L)
    val localReads = localRevision.asStateFlow()

    private val writes = Mutex()
    @Volatile private var session = 0L

    private val counting = Mutex()
    @Volatile private var countSentAt: Long? = null
    private val echoes = WriteEchoes(now)
    private val readTargets: MutableSet<Pair<SourceKind, Long>> = ConcurrentHashMap.newKeySet()

    /**
     * A count sent less than [maxAge] before the call answers it, so callers that queue behind one request share it;
     * with no age, only a count sent after the call does.
     */
    suspend fun refreshCount(maxAge: Long = 0): ApiResult<Long> {
        val asked = now()

        return counting.withLock {
            val sent = countSentAt

            if (sent != null && sent > asked - maxAge) return@withLock ApiResult.Success(badge.value)

            val sending = now()

            inSession(fetchCount) { count ->
                if (count > badge.value) readTargets.clear()
                badge.value = count
                countSentAt = sending
            }
        }
    }

    suspend fun readOnce(
        target: Pair<SourceKind, Long>,
        call: suspend () -> InboxUnreadRepository.TargetRead,
    ): ApiResult<NotificationReadResponse> {
        if (!readTargets.add(target)) return ApiResult.Success(NotificationReadResponse(marked = 0, unreadCount =
            badge.value))

        val result = readTarget(call)

        if (result is ApiResult.Error) readTargets.remove(target)

        return result
    }

    suspend fun readTarget(
        call: suspend () -> InboxUnreadRepository.TargetRead,
    ): ApiResult<NotificationReadResponse> = withContext(NonCancellable) {
        val result = inSession(call) { result ->
            val count = result.inboxCount ?: badge.value
            val countChanged = badge.value != count
            val anyRead = result.response.marked > 0
            badge.value = count

            if (anyRead) echoes.expect()

            if (anyRead || countChanged) changed(localRead = anyRead)
        }

        when (result) {
            is ApiResult.Success -> ApiResult.Success(result.data.response.copy(unreadCount = badge.value))
            is ApiResult.Error -> result
        }
    }

    suspend fun write(
        optimisticCount: (Long) -> Long,
        call: suspend () -> Unit,
    ): ApiResult<Unit> = withContext(NonCancellable) {
        var before = badge.value
        val optimistic = { count: Long -> optimisticCount(count).also { before = count } }

        // The count follows its write before anything else, for the stream's echo of the write to find it there. A page
        // opened with nothing to read under it changes nothing on the server, which then sends no echo.
        val result = inSession({ call(); safeApiCall(fetchCount).dataOrNull() }, optimistic) { count ->
            count?.let(::counted)

            if (count != before) echoes.expect()

            readTargets.clear()
            changed(localRead = true)
        }

        if (result is ApiResult.Error) result else ApiResult.Success(Unit)
    }

    suspend fun heard(announced: Long?): Boolean {
        var news = false

        val answer = inSession({ announced ?: fetchCount() }) { count ->
            news = count != badge.value || !echoes.take(byStream = announced != null)
            counted(count)

            if (news) {
                readTargets.clear()
                changed(localRead = false)
            }
        }

        if (answer is ApiResult.Error && announced == null) refresh(localRead = false)

        return news
    }

    suspend fun refresh(localRead: Boolean) {
        if (localRead) echoes.expect()

        readTargets.clear()
        changed(localRead)
        refreshCount()
    }

    @Synchronized
    fun onSessionEnded() {
        session++
        badge.value = 0
        countSentAt = null
        echoes.forget()
        readTargets.clear()
    }

    private fun counted(count: Long) {
        badge.value = count
        countSentAt = now()
    }

    private fun changed(localRead: Boolean) {
        revision.update { it + 1 }

        if (localRead) localRevision.update { it + 1 }
    }

    /** Serialize requests so that a late count cannot overwrite a read or a change of account. */
    private suspend fun <T> inSession(
        call: suspend () -> T,
        optimisticCount: (Long) -> Long = { it },
        apply: (T) -> Unit,
    ): ApiResult<T> {
        val started = session

        return writes.withLock {
            val previous = synchronized(this) {
                if (started != session) return@withLock ApiResult.Error(HTTP_UNAUTHORIZED, "")

                val count = badge.value
                badge.value = optimisticCount(count)

                count
            }

            val result = safeApiCall(call)
            finish(started, result, previous, apply)

            result
        }
    }

    @Synchronized
    private fun <T> finish(started: Long, result: ApiResult<T>, previous: Long, apply: (T) -> Unit) {
        if (started == session) {
            when (result) {
                is ApiResult.Success -> apply(result.data)
                is ApiResult.Error -> badge.value = previous
            }
        }
    }
}
