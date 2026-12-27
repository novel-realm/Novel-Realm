package com.novelrealm.mobile.core.data.inbox

import com.novelrealm.client.model.SocialNoticeResponse

/**
 * What an alert tells, by the server's word for it, which is the name of the constant. The server may send a word
 * newer than this app: it reads as [UNKNOWN]. A direct message and a message request have no row in the bell; their
 * kinds name the channels of Android they ring on.
 */
enum class NoticeKind {
    MENTION,
    REACTION,
    COMMENT_REPLY,
    NEW_FOLLOWER,
    FOLLOW_REQUEST,
    FOLLOW_REQUEST_ACCEPTED,
    POST_LIKE,
    POST_REPLY,
    FOLLOWED_POST,
    FOLLOWED_REPLY,
    POST_MENTION,
    POST_COMMENT_REPLY,
    POST_COMMENT_MENTION,
    POST_COMMENT_REACTION,
    DM_REACTION,
    DM_ACCEPTED,
    DM_REQUEST,
    DIRECT_MESSAGE,
    UNKNOWN;

    /** Whether the place of the notice is a comment, opened in the reader. */
    val onComment: Boolean get() = this == MENTION || this == REACTION || this == COMMENT_REPLY

    val preference: NoticeKind get() = when (this) {
        FOLLOWED_REPLY -> FOLLOWED_POST
        POST_MENTION, POST_COMMENT_MENTION -> MENTION
        POST_COMMENT_REPLY -> COMMENT_REPLY
        POST_COMMENT_REACTION -> REACTION
        else -> this
    }

    companion object {
        fun of(word: String): NoticeKind = entries.firstOrNull { it.name == word } ?: UNKNOWN
    }
}

val SocialNoticeResponse.noticeKind: NoticeKind get() = NoticeKind.of(kind)
