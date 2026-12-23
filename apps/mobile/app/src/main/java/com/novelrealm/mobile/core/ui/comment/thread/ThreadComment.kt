package com.novelrealm.mobile.core.ui.comment.thread

import com.novelrealm.client.model.ChapterCommentResponse
import com.novelrealm.client.model.CommentReactionsResponse
import com.novelrealm.client.model.CommentVotesResponse
import com.novelrealm.client.model.EmojiTallyResponse
import com.novelrealm.client.model.GifResponse
import com.novelrealm.client.model.MentionResponse
import com.novelrealm.client.model.PassageCommentResponse
import com.novelrealm.mobile.core.designsystem.veil.NrVeilReason
import com.novelrealm.mobile.core.designsystem.veil.veilOf
import com.novelrealm.mobile.core.ui.avatar.AvatarIdentity
import com.novelrealm.mobile.core.ui.gif.attachedGif

/** An emoji reaction on a message: the emoji, how many readers set it, and whether the reader is one of them. */
data class ThreadReaction(
    val emoji: String,
    val count: Long,
    val mine: Boolean,
)

/**
 * A message of a thread, whatever table it comes from. End-of-chapter and passage comments have different models but
 * share one thread, the same on every screen: they meet here.
 */
data class ThreadComment(
    val id: Long,
    val userId: Long?,
    val pseudo: String?,
    val avatarUrl: String?,
    val body: String,
    val mentions: List<MentionResponse> = emptyList(),
    val gif: GifResponse? = null,
    val createdAt: String? = null,
    val mine: Boolean = false,
    val edited: Boolean = false,
    /** A tombstone: the message is deleted but its replies still live. */
    val deleted: Boolean = false,
    val spoiler: Boolean = false,
    val reactions: List<ThreadReaction> = emptyList(),
    val likeCount: Long = 0,
    val dislikeCount: Long = 0,
    /** The direction of the reader's own vote: +1, -1, or 0 when the reader has not voted. */
    val myVote: Int = 0,
    val replies: List<ThreadComment> = emptyList(),
    val highlighted: Boolean = false,
    val sending: Boolean = false,
    val authorDeleted: Boolean = false,
    val passage: Boolean = false,
) {
    val author: AvatarIdentity get() = AvatarIdentity.of(userId, pseudo, avatarUrl, authorDeleted)

    fun veil(revealed: Boolean): NrVeilReason? = veilOf(withheld = false, marked = spoiler, mine, revealed)

    /**
     * The author a reply to this message mentions from the start, for the server tells only the author of the [root]
     * of the thread; null for the root itself, a message of the reader, and one whose author is gone.
     */
    fun mentionedOnReply(root: Boolean): AvatarIdentity? =
        author.takeUnless { root || mine || deleted || it.deleted || it.userId == null || it.pseudo.isNullOrBlank() }
}

fun ThreadComment.highlighting(commentId: Long?): ThreadComment = when (commentId) {
    null -> this
    id -> copy(highlighted = true)
    else -> copy(replies = replies.map { reply -> reply.copy(highlighted = reply.id == commentId) })
}

private fun deletedRoot(id: Long, createdAt: String, replies: List<ThreadComment>, spoiler: Boolean = false) =
    ThreadComment(id, null, null, null, "", createdAt = createdAt, deleted = true, replies = replies, spoiler = spoiler)

fun ChapterCommentResponse.toThreadComment(): ThreadComment =
    if (deleted) deletedRoot(id, createdAt, replies.map { it.toThreadComment() })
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
        authorDeleted = authorDeleted,
        reactions = threadReactions(reactions, myReactions),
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
        passage = true,
        spoiler = spoiler,
        authorDeleted = authorDeleted,
        reactions = threadReactions(reactions, myReactions),
        likeCount = likes,
        dislikeCount = dislikes,
        myVote = myVote,
        replies = replies.map { it.toThreadComment() },
    )

/**
 * The person a reply addresses, when it is not the author of the thread; null otherwise.
 *
 * The server attaches every reply to the root, so the mention inserted when replying is the only trace of the person
 * aimed at, and it carries an id, so it survives a rename. A reply to the root gets no label: it is the default case.
 */
internal fun replyTargetOf(reply: ThreadComment, root: ThreadComment): String? =
    reply.mentions.firstOrNull()
        ?.takeIf { mention -> mention.userId != root.userId && mention.userId != reply.userId }
        ?.pseudo?.takeIf { it.isNotBlank() }

private fun threadReactions(tallies: List<EmojiTallyResponse>, myEmojis: List<String>): List<ThreadReaction> {
    val mine = myEmojis.toSet()

    return tallies.map { ThreadReaction(it.emoji, it.count, it.emoji in mine) }
}

internal fun ThreadComment.containsComment(commentId: Long): Boolean =
    (id == commentId && !deleted) || replies.any { it.id == commentId && !it.deleted }

/** The votes of the message [commentId], root or reply, as the server answers them; null when it is not here. */
fun ThreadComment.votesOf(commentId: Long): CommentVotesResponse? =
    (listOf(this) + replies).firstOrNull { it.id == commentId && !it.deleted }?.let { message ->
        CommentVotesResponse(
            commentId = message.id,
            dislikes = message.dislikeCount,
            likes = message.likeCount,
            myVote = message.myVote,
        )
    }

/** The thread with the votes [updated] copied onto the message they concern. */
fun ThreadComment.withVotes(updated: CommentVotesResponse): ThreadComment = updating(updated.commentId) {
    it.copy(likeCount = updated.likes, dislikeCount = updated.dislikes, myVote = updated.myVote)
}

/** The thread with the reactions [updated] copied onto the message they concern. */
fun ThreadComment.withReactions(updated: CommentReactionsResponse): ThreadComment = updating(updated.commentId) {
    it.copy(reactions = threadReactions(updated.reactions, updated.myReactions))
}

private fun ThreadComment.updating(commentId: Long, transform: (ThreadComment) -> ThreadComment): ThreadComment =
    if (id == commentId) {
        if (deleted) this else transform(this)
    } else {
        copy(replies = replies.map { reply -> if (reply.id == commentId) transform(reply) else reply })
    }
