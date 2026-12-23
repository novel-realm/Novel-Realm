package com.novelrealm.mobile.core.data.notification

import com.novelrealm.client.api.NotificationApi
import com.novelrealm.client.api.SocialInboxApi
import com.novelrealm.client.model.NotificationReadResponse
import com.novelrealm.client.model.NotificationResponse
import com.novelrealm.client.model.PageResponseNotificationResponse
import com.novelrealm.client.model.SocialInboxResponse
import com.novelrealm.client.model.SocialNoticeResponse
import com.novelrealm.client.model.SourceKind
import com.novelrealm.client.model.UnreadCountResponse

private const val MAX_INBOX_PAGE_SIZE = 50

/** What a list call asks, the seq it reads after and the size of its page included. */
data class NotificationQuery(val unreadOnly: Boolean, val after: Long?, val page: Int, val size: Int)

/**
 * A [NotificationApi] that answers each call through its `on...` handler, which a test replaces to answer, record,
 * fail or wait. A call no test set up answers empty. A filter or a page left out of a call fails it: the repository
 * always names both. [onQuery] sees the whole query of a list call, and hands the filter and the page to [onList].
 */
class FakeNotificationApi : NotificationApi, SocialInboxApi {
    var onInbox: suspend (Boolean, String?, Int) -> SocialInboxResponse = { _, _, _ ->
        SocialInboxResponse(emptyList(), null, onUnreadCount().count)
    }

    var onSocialUnread: suspend (String) -> Unit = {}
    var onActive: suspend (List<String>) -> List<String> = { it }
    var onTarget: suspend (String) -> SocialNoticeResponse = { notification(it.substringAfter('-').toLong()).notice() }

    override suspend fun activeAlerts(keys: List<String>) = onActive(keys)

    var onAlerts: suspend (Long, Int) -> List<SocialNoticeResponse> = { after, limit ->
        onQuery(NotificationQuery(true, after, 0, limit)).content.map { it.notice() }
    }

    override suspend fun alerts(after: Long, limit: Int?) = onAlerts(after, requireNotNull(limit))

    override suspend fun markUnread(id: String) = onSocialUnread(id)

    override suspend fun inboxUnreadCount() = UnreadCountResponse(onInbox(false, null, 1).unreadCount)

    override suspend fun unreadGroup(keys: List<String>) = keys.forEach { onSocialUnread(it) }

    override suspend fun noticeTarget(id: String) = onTarget(id)

    override suspend fun readGroup(keys: List<String>) = keys.forEach { onSocialRead(it) }

    var onReadTarget: suspend (String, Long) -> Unit = { _, _ -> }

    override suspend fun readTarget(kind: String, id: Long) = onReadTarget(kind, id)

    fun NotificationResponse.notice() = SocialNoticeResponse(
        id = "bell-$id", seq = seq, kind = type.value, read = read, createdAt = createdAt, actorId = actorId,
        actorPseudo = actorPseudo, actorAvatarUrl = actorAvatarUrl, novelId = novelId, novelTitle = novelTitle,
        chapterId = chapterId, chapterNumber = chapterNumber, commentKind = commentKind?.value, commentId = commentId,
        blockIndex = blockIndex, excerpt = excerpt, eventCount = eventCount,
        novelRef = novelRef, chapterRef = chapterRef,
        actorDeleted = actorDeleted, postId = null, conversationId = null, replyId = null, messageId = null,
    )

    var onSocialRead: suspend (String) -> Unit = { id -> onMarkRead(id.removePrefix("bell-").toLong()) }

    override suspend fun notifications(unreadOnly: Boolean?, cursor: String?, limit: Int?): SocialInboxResponse {
        require(limit != null && limit in 1..MAX_INBOX_PAGE_SIZE)

        return onInbox(requireNotNull(unreadOnly), cursor, limit)
    }

    override suspend fun markRead(id: String) = onSocialRead(id)

    var onList: suspend (unreadOnly: Boolean, page: Int) -> PageResponseNotificationResponse =
        { _, _ -> notificationPage(emptyList()) }
    var onQuery: suspend (NotificationQuery) -> PageResponseNotificationResponse =
        { query -> onList(query.unreadOnly, query.page) }
    var onGet: suspend (Long) -> NotificationResponse = { notification(id = it) }
    var onUnreadCount: suspend () -> UnreadCountResponse = { UnreadCountResponse(0) }
    var onMarkRead: suspend (Long) -> Unit = {}
    var onMarkAllRead: suspend () -> Unit = {}
    var onMarkCommentRead: suspend (SourceKind, Long) -> NotificationReadResponse =
        { _, _ -> NotificationReadResponse(0, 0) }
    var onUnreadIds: suspend (List<Long>) -> List<Long> = { it }

    override suspend fun list(
        unreadOnly: Boolean?,
        after: Long?,
        page: Int?,
        size: Int?,
    ): PageResponseNotificationResponse {
        val query = NotificationQuery(
            unreadOnly = checkNotNull(unreadOnly),
            after = after,
            page = checkNotNull(page),
            size = checkNotNull(size),
        )

        return onQuery(query)
    }

    override suspend fun get(id: Long): NotificationResponse = onGet(id)

    override suspend fun unreadCount(): UnreadCountResponse = onUnreadCount()

    override suspend fun markRead(id: Long) = onMarkRead(id)

    override suspend fun markAllRead() = onMarkAllRead()

    override suspend fun markCommentRead(kind: SourceKind, commentId: Long) = onMarkCommentRead(kind, commentId)

    override suspend fun unreadIds(ids: List<Long>) = onUnreadIds(ids)
}
