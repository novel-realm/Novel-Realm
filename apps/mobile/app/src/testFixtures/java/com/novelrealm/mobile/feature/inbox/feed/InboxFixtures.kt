package com.novelrealm.mobile.feature.inbox.feed

import com.novelrealm.client.model.SocialNoticeResponse

fun inboxNotice(id: String, kind: String = "COMMENT_REPLY", read: Boolean = false) = SocialNoticeResponse(
    postId = null, conversationId = null,
    id = id, kind = kind, seq = 100L, createdAt = "2026-12-05T08:00:00Z", read = read, actorId = 14,
    actorPseudo = "Bob", actorAvatarUrl = null, novelId = 7, novelTitle = "Dune", chapterId = 70,
    chapterNumber = 5, commentKind = "CHAPTER_COMMENT", commentId = 12, blockIndex = null,
    excerpt = "Un passage", eventCount = 1, chapterRef = null, novelRef = null,
    replyId = null, messageId = null,
)
