package com.novelrealm.mobile.core.ui.comment.actions

import com.novelrealm.client.model.CommentVotesResponse

fun CommentVotesResponse.afterVote(value: Int): CommentVotesResponse {
    val next = if (myVote == value) 0 else value

    return copy(
        likes = (likes - share(myVote, LIKE) + share(next, LIKE)).coerceAtLeast(0),
        dislikes = (dislikes - share(myVote, DISLIKE) + share(next, DISLIKE)).coerceAtLeast(0),
        myVote = next,
    )
}

internal const val LIKE = 1
internal const val DISLIKE = -1

private fun share(vote: Int, direction: Int): Long = if (vote == direction) 1 else 0
