package com.novelrealm.mobile.core.ui.discussion

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.novelrealm.client.model.GifResponse
import com.novelrealm.mobile.core.ui.avatar.AvatarIdentity
import com.novelrealm.mobile.core.ui.comment.thread.ThreadComment
import com.novelrealm.mobile.core.ui.comment.thread.containsComment
import com.novelrealm.mobile.core.ui.comment.thread.highlighting

fun pendingComment(body: String, author: AvatarIdentity, gif: GifResponse?,
    spoiler: Boolean = false): ThreadComment =
    ThreadComment(id = -1, userId = author.userId, pseudo = author.pseudo, avatarUrl = author.avatarUrl,
        body = body.trim(),
        gif = gif, mine = true, spoiler = spoiler, sending = true)

/**
 * The messages that wait for the reader to ask for them: those [held] already, and those written since the [previous]
 * ones. An older message the discussion did not hold was uncovered, by a deletion or a block lifted: it is not new.
 */
fun heldArrivals(previous: List<ThreadComment>, incoming: List<ThreadComment>, held: Set<Long>): Set<Long> {
    val newest = previous.flatMap { listOf(it) + it.replies }.maxOfOrNull(ThreadComment::id) ?: 0

    return incoming.flatMap { listOf(it) + it.replies }
        .filter { !it.deleted && !it.mine && (it.id in held || it.id > newest) }
        .mapTo(linkedSetOf(), ThreadComment::id)
}

fun visibleDiscussion(threads: List<ThreadComment>, held: Set<Long>, post: PendingComment?,
    newestFirst: Boolean): List<ThreadComment> {
    val rows = threads.filterNot { it.id in held }.mapNotNull { root ->
        root.project(held, post).takeUnless { it.deleted && it.replies.isEmpty() }
    }

    val addingRoot = post != null && post.rootId == null && post.message.id < 0

    if (!addingRoot) return rows

    return if (newestFirst) listOf(post.message) + rows else rows + post.message
}

/** The thread as shown, the same instance when neither [held] nor [post] touches it, so that its row skips. */
private fun ThreadComment.project(held: Set<Long>, post: PendingComment?): ThreadComment {
    val updated = post?.message
    val shown = updated?.takeIf { it.id == id && !deleted } ?: this
    val added = updated?.takeIf { post.rootId == id && it.id < 0 }
    val touched = replies.any { reply -> reply.id in held || reply.id == updated?.id }

    if (shown === this && added == null && !touched) return this

    val replies = replies.filterNot { it.id in held }.map { reply ->
        updated?.takeIf { it.id == reply.id } ?: reply
    }

    return shown.copy(replies = if (added == null) replies else replies + added)
}

/**
 * [this] where every thread equal to its version in [previous] is that previous instance. The threads are unstable
 * classes, compared by identity: a row skips only when it receives the same instance, so a vote or a new page then
 * recomposes the threads it changed and no other.
 */
fun List<ThreadComment>.reusing(previous: List<ThreadComment>): List<ThreadComment> {
    if (previous.isEmpty()) return this

    val known = previous.associateBy(ThreadComment::id)

    return map { thread -> known[thread.id]?.takeIf { it == thread } ?: thread }
}

private class LastThreads(var value: List<ThreadComment> = emptyList())

/** The threads of [sources], converted once per change of [sources], each unchanged thread keeping its instance. */
@Composable
fun <T> rememberThreads(sources: List<T>, convert: (T) -> ThreadComment): List<ThreadComment> {
    val last = remember { LastThreads() }

    return remember(sources) {
        sources.map(convert).reusing(last.value).also { last.value = it }
    }
}

/** [root] with the message [highlightedId] marked when the thread holds it, else [root] itself, so that it skips. */
@Composable
fun rememberHighlighted(root: ThreadComment, highlightedId: Long?): ThreadComment {
    val target = highlightedId?.takeIf { root.containsComment(it) }

    return remember(root, target) { root.highlighting(target) }
}
