package com.novelrealm.mobile.core.data.likes

import com.novelrealm.client.api.PostCommentApi
import com.novelrealm.client.api.PostConversationApi
import com.novelrealm.client.model.CommentVotesResponse
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.client.model.VoteOnCommentRequest
import com.novelrealm.mobile.core.data.comments.post.PostCommentSource
import com.novelrealm.mobile.core.data.notification.notificationRepository
import com.novelrealm.mobile.core.data.publication.SocialPublicationRepository
import com.novelrealm.mobile.core.data.publication.socialPost
import com.novelrealm.mobile.core.network.dataOrNull
import com.novelrealm.mobile.testing.unusedApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

private const val POST = 7L
private const val REPLY = 15L

class LikesRepositoryTest {
    private val reader = liker(1).copy(mine = true)
    private val other = liker(2)
    private val server = FakeLikeApi(listOf(other))
    private val arrival = CompletableDeferred<Unit>()

    private val conversation = object : PostConversationApi by unusedApi() {
        override suspend fun react(id: Long, reveal: Boolean?): SocialPostResponse {
            arrival.await()
            server.likers = listOf(reader, other)

            return socialPost(id)
        }

        override suspend fun removeReaction(id: Long): SocialPostResponse {
            arrival.await()
            server.likers = listOf(other)

            return socialPost(id)
        }
    }

    private val comments = object : PostCommentApi by unusedApi() {
        override suspend fun vote(id: Long, voteOnCommentRequest: VoteOnCommentRequest, reveal: Boolean?):
            CommentVotesResponse {
            arrival.await()
            server.likers = listOf(reader, other)

            return CommentVotesResponse(id, dislikes = 0, likes = 2, myVote = 1)
        }
    }

    private val publications =
        SocialPublicationRepository(unusedApi(), conversation, unusedApi(), unusedApi(), unusedApi())
    private val replies = PostCommentSource(comments, POST, notificationRepository(), publications.heartLocks) { false }
    private val likes = LikesRepository(server, publications.heartLocks)

    @Test
    fun theListOpenedRightAfterAHeartHoldsTheReader() = runTest {
        val shown = listDuring(LikesTarget.Post(POST)) {
            publications.postReaction(POST, remove = false, reveal = false)
        }

        assertEquals(listOf(reader, other), shown)
    }

    @Test
    fun theListOpenedRightAfterAHeartIsTakenBackHasLostTheReader() = runTest {
        server.likers = listOf(reader, other)

        val shown = listDuring(LikesTarget.Post(POST)) {
            publications.postReaction(POST, remove = true, reveal = false)
        }

        assertEquals(listOf(other), shown)
    }

    @Test
    fun theListOfAReplyWaitsForItsHeartToo() = runTest {
        val shown = listDuring(LikesTarget.Reply(REPLY)) { replies.vote(REPLY, 1, active = true) }

        assertEquals(listOf(reader, other), shown)
    }

    @Test
    fun aHeartOnItsWayHoldsNoOtherList() = runTest {
        val heart = launch(start = CoroutineStart.UNDISPATCHED) {
            publications.postReaction(POST, remove = false, reveal = false)
        }

        val elsewhere = listOf(LikesTarget.Post(POST + 1), LikesTarget.Reply(POST))
        elsewhere.forEach { assertEquals(listOf(other), likes.page(it, 0, reveal = false).dataOrNull()?.content) }

        arrival.complete(Unit)
        heart.join()
    }

    /** The members listed when the list of [target] is asked while [heart] is still on its way to the server. */
    private suspend fun TestScope.listDuring(target: LikesTarget, heart: suspend () -> Unit) = run {
        launch(start = CoroutineStart.UNDISPATCHED) { heart() }

        val list = async(start = CoroutineStart.UNDISPATCHED) { likes.page(target, 0, reveal = false) }
        arrival.complete(Unit)

        list.await().dataOrNull()?.content
    }
}
