package com.novelrealm.mobile.core.data.publication

import com.novelrealm.client.model.PostContentResponse
import com.novelrealm.client.model.PostGifResponse
import com.novelrealm.client.model.PostMediaResponse
import com.novelrealm.client.model.SocialActorResponse
import com.novelrealm.client.model.SocialPostKind
import com.novelrealm.client.model.SocialPostResponse

/** A post of the Fil by the member 1, « Lectrice », with no book, as the server sends it. */
fun socialPost(
    id: Long,
    publishedAt: String = "2026-12-05T12:00:00Z",
    kind: SocialPostKind = SocialPostKind.NOTE,
    text: String? = null,
) = SocialPostResponse(
    author = SocialActorResponse(avatarUrl = null, id = 1, pseudo = "Lectrice"),
    book = null,
    content = text?.let {
        PostContentResponse(card = null, media = emptyList(), mentions = emptyList(),
            quoteId = null, quotedText = null, rating = null,
            reviewId = null, reviewText = null, text = it)
    },
    id = id,
    kind = kind,
    mine = false,
    publishedAt = publishedAt,
    updatedAt = publishedAt,
    reacted = false,
    reactionCount = 0,
    replyCount = 0,
    spoiler = false,
    spoilerHidden = false,
    takenDown = false,
    veil = null,
)

fun gifPost(): SocialPostResponse {
    val post = socialPost(17, text = "One more chapter")
    val gif = PostGifResponse(180, "dance", "still.jpg", "dance.gif", 320)
    val still = PostMediaResponse("GIF", 0, 180, gif.previewUrl, 320)

    return post.copy(content = post.content?.copy(gif = gif, media = listOf(still)))
}
