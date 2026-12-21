package com.novelrealm.mobile.core.data.inbox

import com.novelrealm.client.model.SocialInboxResponse
import com.novelrealm.client.model.SocialNoticeResponse
import com.novelrealm.mobile.core.data.notification.NotificationRepository
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.safeApiCall

class InboxRepository(private val unread: InboxUnreadRepository, private val notifications: NotificationRepository) {
    val changes = notifications.changes

    suspend fun page(unreadOnly: Boolean, cursor: String?) = safeApiCall { unread.page(unreadOnly, cursor) }

    suspend fun acknowledge(id: String?): ApiResult<Unit> = notifications.acknowledge(id?.let { listOf(it) })

    suspend fun markUnread(id: String) = notifications.markUnread(id)

    /** Reloads the badge and, through [changes], every open list, after a notice changed on the server. */
    suspend fun refresh() = notifications.refresh(localRead = true)

    data class Range(val page: SocialInboxResponse, val depth: Int)

    suspend fun firstPages(unreadOnly: Boolean, depth: Int): ApiResult<Range> {
        val rows = mutableListOf<SocialNoticeResponse>()
        var cursor: String? = null
        var loaded = 0

        while (true) {
            when (val result = page(unreadOnly, cursor)) {
                is ApiResult.Error -> return result
                is ApiResult.Success -> {
                    val answer = result.data
                    rows += answer.items
                    loaded++
                    cursor = answer.nextCursor

                    if (cursor == null || loaded >= depth) {
                        return ApiResult.Success(Range(answer.copy(items = rows.distinctBy { it.id }), loaded))
                    }
                }
            }
        }
    }
}
