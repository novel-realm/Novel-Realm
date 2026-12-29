package com.novelrealm.mobile.feature.socialfeed.interaction

import com.novelrealm.client.api.PostCommentApi
import com.novelrealm.client.model.CommentVotesResponse
import com.novelrealm.client.model.VoteOnCommentRequest
import com.novelrealm.mobile.core.data.discussion.chapterComment
import com.novelrealm.mobile.core.data.discussion.chapterCommentPage
import com.novelrealm.mobile.core.data.publication.withoutPublication
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionAction
import com.novelrealm.mobile.core.ui.comment.thread.toThreadComment
import com.novelrealm.mobile.testing.unusedApi
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

internal class PostViewModelHeartTest : PostViewModelTestBase() {
    private val child = chapterComment(41, "Reply").copy(myVote = -1, likes = 3, dislikes = 2)
    private val root = chapterComment(40, "Question").copy(replies = listOf(child))
    private val sent = mutableListOf<Triple<Long, VoteOnCommentRequest, Boolean?>>()
    private val pending = CompletableDeferred<Unit>()
    private var present = true
    private val api = object : PostCommentApi by unusedApi() {
        override suspend fun list(id: Long, sort: String?, page: Int?, size: Int?, reveal: Boolean?) =
            chapterCommentPage(listOf(if (present) root else root.copy(replies = emptyList())))

        override suspend fun vote(id: Long, voteOnCommentRequest: VoteOnCommentRequest, reveal: Boolean?):
            CommentVotesResponse {
            sent += Triple(id, voteOnCommentRequest, reveal)
            pending.await()

            return if (voteOnCommentRequest.active == true) CommentVotesResponse(id, 1, 7, 1)
            else CommentVotesResponse(id, 1, 6, 0)
        }
    }

    private val page by lazy { PostViewModel(posts, viewer, postDiscussion(api)) }
    private val state get() = page.uiState.value.discussion
    private val answer get() = state.threads.single().replies.single()

    private fun open() {
        offline = false
        page.onAction(PostAction.Read(post.id, true))
    }

    private fun heart(active: Boolean) = page.onAction(PostAction.Comment(DiscussionAction.Vote(child.id, 1, active)))

    @Test
    fun aHeartSwitchesAnEarlierDownvoteAndKeepsTheLastConfirmedCount() {
        open()
        heart(true)

        assertEquals(child.copy(myVote = 1, likes = 4, dislikes = 1).toThreadComment(), answer)
        heart(false)
        assertEquals(listOf(Triple(child.id, VoteOnCommentRequest(1, true), true)), sent)

        pending.complete(Unit)
        heart(true)
        assertEquals(1, sent.size)
        assertEquals(7L, answer.likeCount)

        heart(false)
        assertEquals(Triple(child.id, VoteOnCommentRequest(1, false), true), sent.last())
        assertEquals(0 to 6L, answer.myVote to answer.likeCount)
    }

    @Test
    fun aLostConnectionRestoresThePreviousVoteAndBothCounts() {
        open()
        heart(true)
        pending.completeExceptionally(IOException("Offline"))

        assertEquals(child.toThreadComment(), answer)
        assertNotNull(state.actionError)
    }

    @Test
    fun aLateConfirmationCannotBringBackARemovedReply() {
        open()
        heart(true)
        present = false
        page.onAction(PostAction.Read(post.id, true))
        pending.complete(Unit)

        assertEquals(emptyList<Long>(), state.threads.single().replies.map { it.id })
        assertNull(state.actionError)
    }

    @Test
    fun aLateHeartCannotRestoreTheCountOfAWithdrawnPost() {
        val withdrawn = PostUiState(post = post.withoutPublication())

        assertEquals(withdrawn, withdrawn.hearted(post.id, reacted = true, count = 3))
    }
}
