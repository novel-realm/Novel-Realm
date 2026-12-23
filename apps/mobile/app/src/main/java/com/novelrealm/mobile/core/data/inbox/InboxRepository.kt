package com.novelrealm.mobile.core.data.inbox

import com.novelrealm.client.model.SocialInboxResponse
import com.novelrealm.client.model.SocialNoticeResponse
import com.novelrealm.mobile.core.data.notification.NotificationRepository
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.safeApiCall

class InboxRepository(private val unread: InboxUnreadRepository, private val notifications: NotificationRepository) {
    val changes = notifications.changes
    val opening = notifications.tapped.keys

    suspend fun page(unreadOnly: Boolean, cursor: String?) = safeApiCall { unread.page(unreadOnly, cursor) }

    /** Null acknowledges the whole inbox; a group is one write, whatever the lines it gathers. */
    suspend fun acknowledge(keys: List<String>?): ApiResult<Unit> = notifications.mark(keys, read = true)

    suspend fun markUnread(keys: List<String>): ApiResult<Unit> = notifications.mark(keys, read = false)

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
