package com.novelrealm.mobile.core.ui.comment.thread

import com.novelrealm.client.model.ChapterCommentResponse
import com.novelrealm.client.model.PassageCommentResponse
import com.novelrealm.mobile.core.ui.gif.attachedGif

internal fun deletedRoot(id: Long, createdAt: String?, replies: List<ThreadComment>, spoiler: Boolean) =
    ThreadComment(id, null, null, null, "", createdAt = createdAt, deleted = true, replies = replies, spoiler = spoiler)

fun ChapterCommentResponse.toThreadComment(): ThreadComment =
    if (deleted) deletedRoot(id, createdAt, replies.map { it.toThreadComment() }, spoiler)
    else ThreadComment(
        id = id,
        userId = userId,
        pseudo = pseudo,
        avatarUrl = avatarUrl,
        body = body.orEmpty(),
        mentions = mentions,
        gif = attachedGif(),
        createdAt = createdAt,
        mine = mine,
        edited = edited,
        mayRemove = mine || removable,
        spoiler = ownSpoiler ?: spoiler,
        authorDeleted = authorDeleted,
        reactions = threadReactions(reactions, myReactions),
        myReactions = myReactions,
        likeCount = likes,
        dislikeCount = dislikes,
        myVote = myVote,
        replies = replies.map { it.toThreadComment() },
    )

fun PassageCommentResponse.toThreadComment(): ThreadComment =
    if (deleted) deletedRoot(id, createdAt, replies.map { it.toThreadComment() }, spoiler)
    else ThreadComment(
        id = id,
        userId = userId,
        pseudo = pseudo,
        avatarUrl = avatarUrl,
        body = body,
        mentions = mentions,
        gif = attachedGif(),
        createdAt = createdAt,
        mine = mine,
        edited = edited,
        spoiler = ownSpoiler ?: spoiler,
        authorDeleted = authorDeleted,
        reactions = threadReactions(reactions, myReactions),
        myReactions = myReactions,
        likeCount = likes,
        dislikeCount = dislikes,
        myVote = myVote,
        replies = replies.map { it.toThreadComment() },
    )
