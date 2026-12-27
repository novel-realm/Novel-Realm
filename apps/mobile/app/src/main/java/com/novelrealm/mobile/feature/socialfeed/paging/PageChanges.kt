package com.novelrealm.mobile.feature.socialfeed.paging

import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.data.publication.samePublication
import com.novelrealm.mobile.core.data.paging.READ_AGAIN_ROWS
import com.novelrealm.mobile.core.data.publication.PostChange
import com.novelrealm.mobile.core.data.publication.after
import com.novelrealm.mobile.feature.socialfeed.timeline.FeedUiState
import com.novelrealm.mobile.feature.socialfeed.timeline.OlderPage

// Reapply in-flight changes so the answer cannot bring back a deleted post or a muted author.
internal class PageChanges {
    val changes = mutableListOf<PostChange>()
    val restricted = mutableSetOf<Long>()

    fun applied(rows: List<SocialPostResponse>): List<SocialPostResponse> =
        changes.fold(rows.filterNot { it.author.id in restricted }) { posts, change -> posts.after(change) }

    fun newest(rows: List<SocialPostResponse>): List<SocialPostResponse> {
        val newest = changes.filterIsInstance<PostChange.Published>().fold(rows) { posts, change ->
            posts.merging(listOf(change.post))
        }

        return applied(newest)
    }
}

internal fun List<SocialPostResponse>.reaches(post: SocialPostResponse?): Boolean =
    post == null || lastOrNull()?.isLaterThan(post) == false

internal val FeedUiState.lastReadAgain: SocialPostResponse?
    get() = posts.getOrNull(READ_AGAIN_ROWS - 1) ?: posts.lastOrNull()

// A pull shows new posts immediately. A poll leaves them under the pill.
internal fun FeedUiState.withHead(rows: List<SocialPostResponse>, cursor: String?): FeedUiState {
    val sent = rows.firstOrNull { it.mine }?.id?.takeIf { awaitsSent }
    val page = refreshed(rows, cursor).let { if (pulling) it.withArrivals() else it }

    return page.copy(loaded = true, busy = false, pulling = false, error = null,
        older = OlderPage.Idle, sentId = sent ?: sentId, awaitsSent = false)
}

internal fun FeedUiState.withOlder(rows: List<SocialPostResponse>, cursor: String?): FeedUiState =
    copy(posts = (posts + rows).distinctBy { it.id }, cursor = cursor, busy = false, older = OlderPage.Idle)

internal fun FeedUiState.withArrivals(): FeedUiState =
    copy(posts = posts.merging(pending), pending = emptyList())

internal fun FeedUiState.refreshed(rows: List<SocialPostResponse>, next: String?): FeedUiState {
    if (!loaded) return copy(posts = rows, cursor = next, loaded = true)

    val first = posts.firstOrNull()
    val arrivals = rows.takeWhile { first == null || it.isLaterThan(first) }.filterNot { it.mine }
    val waiting = arrivals.mapTo(mutableSetOf()) { it.id }
    val visible = rows.filterNot { it.id in waiting }
    val tail = rows.lastOrNull()
    val older = if (next != null && tail != null) posts.filter { tail.isLaterThan(it) } else emptyList()

    val pendingRows = arrivals.filterNot { it.id in removed || it.author.id in silenced }
    val hidden = posts.filter { it.id in removed }

    val merged = hidden.merging(visible + older)

    return copy(posts = merged, pending = pendingRows, revealed = stillRevealed(merged),
        cursor = if (older.isEmpty()) next else cursor)
}

private fun FeedUiState.stillRevealed(rows: List<SocialPostResponse>): Map<Long, SocialPostResponse> {
    if (revealed.isEmpty()) return revealed

    return buildMap {
        for (post in rows) {
            val previous = revealed[post.id] ?: continue

            if (post.samePublication(previous)) put(post.id, previous)
        }
    }
}

internal fun SocialPostResponse.isLaterThan(other: SocialPostResponse): Boolean {
    val order = java.time.Instant.parse(publishedAt).compareTo(java.time.Instant.parse(other.publishedAt))

    return order > 0 || order == 0 && id > other.id
}

/** Merge two newest-first lists. A post from the incoming page replaces its earlier copy. */
internal fun List<SocialPostResponse>.merging(incoming: List<SocialPostResponse>): List<SocialPostResponse> {
    if (isEmpty() || incoming.isEmpty()) return if (isEmpty()) incoming else this

    val fresh = incoming.mapTo(mutableSetOf()) { it.id }

    val merged = ArrayList<SocialPostResponse>(size + incoming.size)
    var next = 0

    for (current in this) {
        if (current.id in fresh) continue

        while (next < incoming.size && incoming[next].isLaterThan(current)) merged.add(incoming[next++])
        merged.add(current)
    }

    merged.addAll(incoming.subList(next, incoming.size))

    return merged
}
