package com.novelrealm.mobile.core.data.inbox

import com.novelrealm.client.api.SocialInboxApi
import com.novelrealm.client.model.NotificationReadResponse
import com.novelrealm.client.model.SocialInboxResponse
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val PAGE_SIZE = 20

/** The most lines the server takes in one write of a group. */
private const val GROUP_SIZE = 100

/** Serialize changes and page reads. The server owns the unread filter and the badge across devices. */
class InboxUnreadRepository(internal val api: SocialInboxApi) {
    private val writes = Mutex()

    internal suspend fun page(unread: Boolean, cursor: String?, limit: Int = PAGE_SIZE): SocialInboxResponse =
        writes.withLock { api.notifications(unread, cursor, limit) }

    internal suspend fun count(): Long = writes.withLock { api.inboxUnreadCount().count }

    internal suspend fun markUnread(keys: List<String>) = writes.withLock {
        if (keys.size == 1) api.markUnread(keys.single()) else keys.chunked(GROUP_SIZE).forEach { api.unreadGroup(it) }
    }

    internal suspend fun acknowledge(keys: List<String>?) = writes.withLock {
        when {
            keys == null -> api.markAllRead()
            keys.size == 1 -> api.markRead(keys.single())
            else -> keys.chunked(GROUP_SIZE).forEach { api.readGroup(it) }
        }
    }

    internal suspend fun readTarget(write: suspend () -> NotificationReadResponse): TargetRead = writes.withLock {
        val response = write()
        val count = if (response.marked > 0) api.inboxUnreadCount().count else null

        TargetRead(response, count)
    }

    internal data class TargetRead(val response: NotificationReadResponse, val inboxCount: Long?)
}
