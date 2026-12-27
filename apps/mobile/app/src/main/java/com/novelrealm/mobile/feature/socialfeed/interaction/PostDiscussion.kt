package com.novelrealm.mobile.feature.socialfeed.interaction

import com.novelrealm.client.model.CreateChapterCommentRequest
import com.novelrealm.mobile.core.data.account.Restriction
import com.novelrealm.mobile.core.data.account.RestrictionChange
import com.novelrealm.mobile.core.data.comments.discussion.Discussion
import com.novelrealm.mobile.core.data.comments.discussion.DiscussionHost
import com.novelrealm.mobile.core.data.comments.draft.CommentField
import com.novelrealm.mobile.core.data.comments.draft.slot
import com.novelrealm.mobile.core.data.comments.post.PostDiscussionStore
import com.novelrealm.mobile.core.ui.comment.discussion.ComposerTarget
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionAction
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionUiState
import com.novelrealm.mobile.core.ui.comment.thread.ThreadComment
import kotlinx.coroutines.flow.StateFlow

internal class PostDiscussion(
    private val store: PostDiscussionStore,
    private val state: StateFlow<PostUiState>,
    private val host: DiscussionHost,
) {
    private var discussion: Discussion<CreateChapterCommentRequest>? = null
    private var opened = false
    private val restricted = mutableSetOf<Pair<Long, Restriction>>()
    private val reported = mutableSetOf<Long>()

    fun sync() {
        val page = state.value
        val id = page.post?.id

        if (id == null || !page.open) {
            if (opened) discussion?.close()
            opened = false

            return
        }

        if (opened) {
            discussion?.refresh()

            return
        }

        val source = store.source(id) { state.value.revealed }
        val space = discussion ?: Discussion(source, host, store.composer, store.drafts).also {
            it.follow()
            discussion = it
        }

        val name = id.toString()
        opened = true

        space.open(CommentField(name, slot = { target ->
            if (target == ComposerTarget.NewThread) name else "$name-${target.slot}"
        }, recount = space::reload))

        space.refreshGifs()
    }

    fun dispatch(action: DiscussionAction) {
        if (opened || action is DiscussionAction.FinishRemoval) discussion?.onAction(action)
    }

    fun restrict(change: RestrictionChange) {
        val rule = change.memberId to change.restriction

        if (change.active) restricted += rule else restricted -= rule
        filterAndRefresh()
    }

    fun reported(id: Long) {
        reported += id
        filterAndRefresh()
    }

    private fun filterAndRefresh() {
        if (!opened) return

        host.update { it.withoutHidden() }
        discussion?.refresh()
    }

    fun apply(change: (DiscussionUiState) -> DiscussionUiState): PostUiState {
        val before = state.value
        val next = change(before.discussion)
        val fresh = if (next.threads === before.discussion.threads) next else next.withoutHidden()
        val post = before.post
        val loaded = before.discussion.isLoading && !fresh.isLoading && fresh.error == null
        val counted = opened && (loaded || fresh.total != before.discussion.total) &&
            (fresh.threads.isNotEmpty() || fresh.endReached)

        return before.copy(discussion = fresh, post = if (counted) post?.copy(replyCount = fresh.total) else post)
    }

    private fun DiscussionUiState.withoutHidden(): DiscussionUiState {
        if (restricted.isEmpty() && reported.isEmpty()) return this

        val kept = threads.filterNot { hidden(it) }.map { root ->
            if (root.replies.any(::hidden)) root.copy(replies = root.replies.filterNot(::hidden)) else root
        }.filterNot { it.deleted && it.replies.isEmpty() }

        val dropped = threads.liveCount() - kept.liveCount()

        return copy(threads = kept, total = (total - dropped).coerceAtLeast(0))
    }

    private fun hidden(comment: ThreadComment) = comment.id in reported || restricted.any { it.first == comment.userId }

    private fun List<ThreadComment>.liveCount() = count { !it.deleted } + sumOf { it.replies.size }
}
