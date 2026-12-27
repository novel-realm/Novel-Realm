package com.novelrealm.mobile.core.data.publication

import com.novelrealm.client.model.SocialActorResponse
import com.novelrealm.client.model.SocialPostKind
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.ui.date.parseInstant
import com.novelrealm.mobile.core.ui.postmenu.editable

sealed interface PostChange {
    /** A post the server took from the account still signed in: a note, a quote or a review. */
    data class Published(val post: SocialPostResponse) : PostChange

    data class Edited(val post: SocialPostResponse, val pending: Boolean = false) : PostChange

    data class Reacted(val id: Long, val reacted: Boolean, val count: Long) : PostChange
    data class Visibility(val id: Long, val authorId: Long, val kind: SocialPostKind,
        val hidden: Boolean) : PostChange {
        constructor(post: SocialPostResponse, hidden: Boolean) : this(post.id, post.author.id, post.kind, hidden)
    }

    data class Replied(val id: Long, val count: Long) : PostChange

    sealed interface Removal : PostChange {
        fun matches(post: SocialPostResponse): Boolean

        fun remaining(post: SocialPostResponse): SocialPostResponse?
    }

    data class Withdrawn(val id: Long, val thread: SocialPostResponse? = null,
        val keepKnownReplies: Boolean = false) : Removal {
        override fun matches(post: SocialPostResponse) = post.id == id

        override fun remaining(post: SocialPostResponse): SocialPostResponse? =
            thread ?: post.takeIf { keepKnownReplies && it.replyCount > 0 }?.withoutPublication()
    }

    /** The member reported the review [id]: it leaves them with every post that shares it, veiled ones included. */
    data class ReviewReported(val id: Long) : Removal {
        override fun matches(post: SocialPostResponse) = (post.content?.reviewId ?: post.veil?.reviewId) == id

        override fun remaining(post: SocialPostResponse): SocialPostResponse? = null
    }

    data class Detached(val kind: SocialPostKind, val sourceId: Long) : Removal {
        override fun matches(post: SocialPostResponse): Boolean = when (kind) {
            SocialPostKind.QUOTE -> post.content?.quoteId == sourceId
            SocialPostKind.REVIEW -> post.content?.reviewId == sourceId
            else -> false
        }

        override fun remaining(post: SocialPostResponse): SocialPostResponse? {
            val words = post.content?.takeIf { !it.text.isNullOrBlank() }
                ?: return post.takeIf { it.replyCount > 0 }?.withoutPublication(attachment = true)

            return post.copy(attachmentDeleted = true, content = words.copy(card = null, media = emptyList(),
                quoteId = null, quotedText = null, rating = null, reviewId = null, reviewText = null))
        }
    }
}

/** This post once [change] happened to it: null when nothing of it is left. The change of another post leaves it. */
fun SocialPostResponse.after(change: PostChange): SocialPostResponse? = when (change) {
    is PostChange.Published -> change.post.takeIf { it.id == id } ?: this
    is PostChange.Edited -> revised(change.post)
    is PostChange.Reacted -> if (change.id == id) copy(reacted = change.reacted, reactionCount = change.count) else this
    is PostChange.Replied -> if (change.id == id) copy(replyCount = change.count) else this
    is PostChange.Removal -> if (change.matches(this)) change.remaining(this) else this
    is PostChange.Visibility -> this
}

/** Keep hearts and comments received while saving. A withdrawn post or a visitor's preview stays as it is. */
private fun SocialPostResponse.revised(edit: SocialPostResponse): SocialPostResponse {
    if (id != edit.id || !editable || attachmentDeleted != edit.attachmentDeleted) return this

    val newer = updatedAt != edit.updatedAt && compareValues(parseInstant(updatedAt), parseInstant(edit.updatedAt)) > 0

    return if (newer) this else copy(content = edit.content, book = edit.book, spoiler = edit.spoiler,
        edited = edit.edited, updatedAt = edit.updatedAt)
}

/** The posts of a list once [change] happened. */
fun List<SocialPostResponse>.after(change: PostChange): List<SocialPostResponse> = mapNotNull { it.after(change) }

/** A pending withdrawal or a successful deletion whose follow-up read could not reach the server. */
fun SocialPostResponse.withoutPublication(attachment: Boolean = false): SocialPostResponse = copy(
    deleted = true,
    attachmentDeleted = attachment,
    kind = if (attachment) kind else SocialPostKind.NOTE,
    author = SocialActorResponse(avatarUrl = null, id = 0, pseudo = ""),
    book = null,
    content = null,
    mine = false,
    reacted = false,
    reactionCount = 0,
    veil = null,
)
