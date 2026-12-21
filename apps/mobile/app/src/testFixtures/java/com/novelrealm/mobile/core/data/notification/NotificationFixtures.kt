package com.novelrealm.mobile.core.data.notification

import com.novelrealm.client.model.NotificationResponse
import com.novelrealm.client.model.NotificationType
import com.novelrealm.client.model.PageResponseNotificationResponse
import com.novelrealm.mobile.core.data.inbox.InboxUnreadRepository

fun notificationRepository(api: FakeNotificationApi = FakeNotificationApi()) =
    NotificationRepository(api, InboxUnreadRepository(api))

/** A reply notification that names nothing it could open, which a test completes with `copy`. */
fun notification(id: Long, read: Boolean = false): NotificationResponse = NotificationResponse(
    actorAvatarUrl = null,
    actorId = null,
    actorPseudo = null,
    blockIndex = null,
    chapterId = null,
    chapterNumber = null,
    chapterTitle = null,
    commentId = null,
    commentKind = null,
    createdAt = "",
    eventCount = 1,
    excerpt = null,
    id = id,
    novelCoverUrl = null,
    novelId = null,
    novelTitle = null,
    read = read,
    seq = id,
    type = NotificationType.COMMENT_REPLY,
    chapterRef = null,
    novelRef = null,
)

/** One page of notifications; [totalPages] says whether more follow. */
fun notificationPage(
    content: List<NotificationResponse>,
    page: Int = 0,
    totalPages: Int = 1,
): PageResponseNotificationResponse = PageResponseNotificationResponse(
    content = content,
    page = page,
    propertySize = content.size,
    totalElements = content.size.toLong(),
    totalPages = totalPages,
)
