package com.novelrealm.mobile.feature.socialfeed.interaction

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.account.RestrictionChange
import com.novelrealm.mobile.core.data.publication.SocialPublicationRepository
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.core.ui.paging.NextPage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val REACH_PAGES = 5

/** The replies of a post, page after page from the newest, read beside what the member does on the page meanwhile. */
internal class ReplyPages(private val page: StateFlow<PostUiState>, private val scope: CoroutineScope,
    private val posts: SocialPublicationRepository, private val update: ((PostUiState) -> PostUiState) -> Unit) {
    private var read: Job? = null
    private val restrictedDuringRead = mutableListOf<RestrictionChange>()

    fun onAction(action: PostAction) {
        when (action) {
            is PostAction.Replies -> load(action)
            is PostAction.Reach -> scope.launch { reach(action) }
            PostAction.Reached -> update { it.copy(reached = null) }
            else -> Unit
        }
    }

    /** A page already on its way must not bring back the replies of a member blocked or muted since. */
    fun restricted(change: RestrictionChange) {
        if (read?.isActive == true) restrictedDuringRead += change
    }

    /** Gives way to the post read again, which says itself where its replies go on. */
    fun stop() {
        read?.cancel()
        update { it.copy(nextPage = NextPage(it.nextPage.cursor)) }
    }

    /** Reads the page [action] asks for, unless one is already on its way or another action of the page goes first. */
    private fun load(action: PostAction.Replies): Job? {
        if (page.value.nextPage.loading || page.value.busy) return read

        restrictedDuringRead.clear()
        update { it.copy(nextPage = it.nextPage.started()) }

        return scope.launch {
            val result = posts.postReplies(action.id, action.reveal, action.cursor)
            ensureActive()

            if (page.value.removed == null) update { it.withReplies(result) }
        }.also { read = it }
    }

    private fun PostUiState.withReplies(result: ApiResult<ReplySlice>): PostUiState = when (result) {
        is ApiResult.Error -> copy(nextPage = nextPage.failed(result.toUiText()))
        is ApiResult.Success -> copy(replies = (replies + result.data.items).distinctBy { it.id },
            nextPage = nextPage.advanced(result.data.nextCursor), repliesLoaded = true)
            .afterRestrictions(restrictedDuringRead)
    }

    /**
     * Brings the reply a notification leads to among those of the page, once the read under way ends. The newest
     * replies come first, so that the older ones are read until the page that would hold it, or the fifth.
     */
    private suspend fun reach(action: PostAction.Reach) {
        repeat(REACH_PAGES) {
            val current = page.first { shown -> !shown.busy }

            if (current.isBefore(action.reply)) {
                load(PostAction.Replies(action.id, action.reveal, current.nextPage.cursor))?.join()
            }
        }

        update { current ->
            when {
                current.replies.any { it.id == action.reply } -> current.copy(reached = action.reply)
                current.error != null || current.nextPage.error != null -> current
                else -> current.copy(notice = UiText.Resource(R.string.feed_reply_unreachable_message))
            }
        }
    }
}

/** Whether [reply] is older than the replies read so far, with more to read. */
private fun PostUiState.isBefore(reply: Long): Boolean =
    nextPage.error == null && nextPage.cursor != null && (replies.lastOrNull()?.id ?: Long.MAX_VALUE) > reply
