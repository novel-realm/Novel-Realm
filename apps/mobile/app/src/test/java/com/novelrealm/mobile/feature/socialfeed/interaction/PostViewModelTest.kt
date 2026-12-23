package com.novelrealm.mobile.feature.socialfeed.interaction

import com.novelrealm.client.model.ReportReason
import com.novelrealm.client.model.SocialReplyResponse
import com.novelrealm.mobile.core.data.account.FakeProfileApi
import com.novelrealm.mobile.core.data.account.MemberCommand
import com.novelrealm.mobile.core.data.account.userRepository
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.R
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import com.novelrealm.client.api.MemberProfileApi
import com.novelrealm.client.api.MemberSafetyApi
import com.novelrealm.client.api.PostConversationApi
import com.novelrealm.client.api.PostModerationApi
import com.novelrealm.client.api.SocialFeedApi
import com.novelrealm.client.api.SocialPublicationApi
import com.novelrealm.client.model.CursorPageResponseSocialReplyResponse
import com.novelrealm.client.model.PinnedPostRequest
import com.novelrealm.client.model.SocialActorResponse
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.client.model.SocialPreferencesResponse
import com.novelrealm.client.model.SocialReplyRequest
import com.novelrealm.client.model.SocialReportRequest
import com.novelrealm.client.model.SpoilerMode
import com.novelrealm.mobile.core.data.account.MemberApiFixture
import com.novelrealm.mobile.core.data.account.MemberRepository
import com.novelrealm.mobile.core.data.composer.LocalDraftStore
import com.novelrealm.mobile.core.data.publication.SocialPublicationRepository
import com.novelrealm.mobile.core.data.publication.socialPost
import com.novelrealm.mobile.core.data.publication.withoutPublication
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.unusedApi
import java.io.IOException
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import org.junit.Rule
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.rules.TemporaryFolder
import retrofit2.HttpException
import retrofit2.Response

internal class PostViewModelTest : PostViewModelTestBase() {
    @Test
    fun aWithdrawalKeepsThePageOpenUntilTheLastVisibleReplyIsRemoved() {
        showTheStoredReply()
        model.onAction(PostAction.Withdraw(post))
        confirmWithdrawal()

        assertEquals(listOf(post.id), withdrawals)
        assertEquals(true, model.uiState.value.post?.deleted)
        assertEquals(null, model.uiState.value.removed)
        assertEquals(null, model.uiState.value.revealedContent)
        assertEquals(listOf(reply), model.uiState.value.replies)

        model.onAction(PostAction.RemoveReply(reply))

        model.onAction(PostAction.ReplyRemoval(removalNotice(), undo = false))

        assertEquals(PostModeration.Delete, model.uiState.value.removed)
    }

    @Test
    fun confirmingTheLastReplyRemovalClosesTheThreadEvenWhenStagedBeforeWithdrawalFinished() {
        withdrawWithLastReplyPending()

        model.onAction(PostAction.ReplyRemoval(removalNotice(), undo = false))

        assertEquals(listOf(reply.id), removedReplies)
        assertEquals(PostModeration.Delete, model.uiState.value.removed)
        assertEquals(null, model.uiState.value.post)
    }

    @Test
    fun undoingTheLastReplyRemovalAfterWithdrawalRestoresExactlyOneReply() = undoReplyRemoval(failRead = false)

    @Test
    fun theLastReplyCanStillBeRestoredWhenTheReadAfterWithdrawalFails() = undoReplyRemoval(failRead = true)

    private fun undoReplyRemoval(failRead: Boolean) {
        withdrawWithLastReplyPending(failRead)

        model.onAction(PostAction.ReplyRemoval(removalNotice(), undo = true))

        assertEquals(listOf(reply), model.uiState.value.replies)
        assertEquals(1L, model.uiState.value.post?.replyCount)
        assertEquals(emptyList<Long>(), removedReplies)
    }

    private fun withdrawWithLastReplyPending(failRead: Boolean = false) {
        showTheStoredReply()
        model.onAction(PostAction.Withdraw(post))
        model.onAction(PostAction.RemoveReply(reply))

        offline = failRead
        confirmWithdrawal()

        assertEquals(true, model.uiState.value.post?.deleted)
        assertEquals(0L, model.uiState.value.post?.replyCount)
        assertEquals(emptyList<SocialReplyResponse>(), model.uiState.value.replies)
        assertEquals(null, model.uiState.value.removed)
    }

    @Test
    fun failureToReadTheRemainingThreadDoesNotRestoreTheWithdrawnWords() {
        showTheStoredReply()
        offline = true
        model.onAction(PostAction.Withdraw(post))
        confirmWithdrawal()

        assertEquals(listOf(reply), model.uiState.value.replies)
        assertEquals(true, model.uiState.value.post?.deleted)
        assertEquals(null, model.uiState.value.post?.content)
    }

    private fun confirmWithdrawal() {
        val notice = model.uiState.value.deleting.single().notice
        model.onAction(PostAction.ResolveWithdrawal(notice.id, undo = false))
    }

    @Test
    fun retriesRevealAndLaterRepliesWithTheirOriginalArguments() {
        val read = PostAction.Read(post.id, true)
        repeatAfterFailure(read)
        assertEquals(listOf(read, read), calls)

        val polled = post.copy(spoilerHidden = true, content = null, reactionCount = 2)
        assertEquals(post.copy(reactionCount = 2), model.uiState.value.display(polled))

        laterPage = true
        model.onAction(PostAction.Replies(post.id, true, null))
        assertEquals("older", model.uiState.value.nextPage.cursor)

        val page = PostAction.Replies(post.id, true, "older")
        offline = true
        model.onAction(page)
        assertTrue(model.uiState.value.nextPage.canStart(retry = true))
        assertNull(model.uiState.value.error)

        offline = false
        model.onAction(page)
        assertEquals(listOf(page, page), calls.takeLast(2))
        assertEquals(listOf(received, reply.copy(id = 9)), model.uiState.value.replies)
    }

    @Test
    fun theRepliesAreServedWhileTheAccountIsStillBeingRead() {
        val account = FakeProfileApi().apply { onMe = { awaitCancellation() } }
        val waiting = PostViewModel(posts, members.relationships, userRepository(account))
        offline = false
        stored = true

        waiting.onAction(PostAction.Read(post.id, true))
        assertEquals(false, waiting.uiState.value.busy)

        waiting.onAction(PostAction.Replies(post.id, true, null))
        assertEquals(listOf(reply), waiting.uiState.value.replies)
    }

    @Test
    fun aRemovedReplyLeavesAtOnceComesBackOnAnnulerAndReachesTheServerOnceItsNoticeEnds() {
        showTheStoredReply()

        model.onAction(PostAction.RemoveReply(reply))
        assertEquals(emptyList<SocialReplyResponse>(), model.uiState.value.replies)
        assertEquals(reply, model.uiState.value.removingReplies.single().key.value)

        model.onAction(PostAction.ReplyRemoval(removalNotice(), undo = true))
        assertEquals(listOf(reply), model.uiState.value.replies)
        assertEquals(emptyList<Long>(), removedReplies)

        model.onAction(PostAction.RemoveReply(reply))
        model.onAction(PostAction.ReplyRemoval(removalNotice(), undo = false))
        assertEquals(emptyList<SocialReplyResponse>(), model.uiState.value.replies)
        assertEquals(emptyList<Any>(), model.uiState.value.removingReplies)
        assertEquals(listOf(reply.id), removedReplies)
    }

    private fun removalNotice() = model.uiState.value.removingReplies.single().notice.id

    @Test
    fun aReportedReplyLeavesThePageAndTheCountSilently() {
        showTheStoredReply()

        model.onAction(PostAction.ReportReply(post.id, reply, ReportReason.SPAM))

        assertEquals(listOf(reply.id to ReportReason.SPAM), reportedReplies)
        assertEquals(emptyList<SocialReplyResponse>(), model.uiState.value.replies)
        assertEquals(null, model.uiState.value.notice)
        assertEquals(0L, model.uiState.value.post?.replyCount)
    }

    @Test
    fun mutingAMemberTakesTheirRepliesAwayAndKeepsTheirPostOpen() = runTest {
        showTheStoredReply()

        members.relationships.change(actor.id, MemberCommand.Mute)

        assertEquals(emptyList<SocialReplyResponse>(), model.uiState.value.replies)
        assertEquals(0L, model.uiState.value.post?.replyCount)
        assertEquals(null, model.uiState.value.removed)
    }

    @Test
    fun blockingTheAuthorOfThePostClosesItsPage() = runTest {
        showTheStoredReply()

        members.relationships.change(actor.id, MemberCommand.Block)

        assertEquals(PostModeration.Block, model.uiState.value.removed)
        assertEquals(null, model.uiState.value.post)
    }

    private fun showTheStoredReply() {
        offline = false
        stored = true
        model.onAction(PostAction.Read(post.id, true))
        model.onAction(PostAction.Replies(post.id, true, null))
        assertEquals(listOf(reply), model.uiState.value.replies)
    }

    @Test
    fun aPostHiddenFromItsPageClosesItAndLeavesItsUndoToTheScreenBehind() {
        model.onAction(PostAction.Moderate(post, PostModeration.Hide))

        assertEquals(PostModeration.Hide, model.uiState.value.removed)
        assertEquals(listOf(post), posts.hiddenFromPage.entries.value)
    }

    @Test
    fun pinningAQuoteFromItsPageKeepsThePageOpen() {
        model.onAction(PostAction.Moderate(post, PostModeration.Pin))

        assertEquals(listOf(post.id), pins)
        assertNull(model.uiState.value.removed)
        assertNull(model.uiState.value.error)
    }

    @Test
    fun forgetsAFailureOnceItsNoticeIsDismissed() {
        val read = PostAction.Read(post.id, true)
        model.onAction(read)
        assertEquals(read, model.uiState.value.failed)

        model.onAction(PostAction.ClearError)
        assertEquals(null, model.uiState.value.failed)
        assertEquals(null, model.uiState.value.error)
    }

    @Test
    fun aPostThatIsGoneSaysSoAndIsNotTriedAgain() {
        gone = true
        model.onAction(PostAction.Read(post.id, false))

        assertEquals(UiText.Resource(R.string.error_api_resource_unavailable), model.uiState.value.error)
        assertNull(model.uiState.value.failed)
    }

    @Test
    fun aRefusedHeartGoesBackWithANotice() {
        model.onAction(PostAction.React(post, true))

        assertEquals(false to 0L, model.uiState.value.post?.let { it.reacted to it.reactionCount })
        assertEquals(UiText.Resource(R.string.feed_like_failed_message), model.uiState.value.notice)
        assertEquals(emptyList<PostAction>(), calls)
    }

    private fun repeatAfterFailure(action: PostAction) {
        offline = true
        model.onAction(action)
        offline = false
        model.onAction(requireNotNull(model.uiState.value.failed))
    }
}

/** A post of another member with one reply, on a server that answers, is unreachable or loses its answer. */
internal open class PostViewModelTestBase {
    @get:Rule
    val dispatcher = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    protected val actor = SocialActorResponse(avatarUrl = null, id = 1, pseudo = "Reader")
    protected val post = socialPost(7, text = "A chapter").copy(author = actor, replyCount = 1)
    protected val reply = SocialReplyResponse(actor, "draft", 15, true, post.publishedAt, true)
    protected val received = reply.copy(mine = false)
    protected val calls = mutableListOf<PostAction>()
    protected var offline = true
    protected var gone = false
    protected var laterPage = false
    protected var newest = emptyList<SocialReplyResponse>()
    protected var stored = false
    protected var answer: CompletableDeferred<Unit>? = null
    protected var olderReplies: CompletableDeferred<Unit>? = null
    protected val submissionKeys = mutableListOf<String>()
    protected val removedReplies = mutableListOf<Long>()
    protected val reportedReplies = mutableListOf<Pair<Long, ReportReason?>>()

    private val feed = object : SocialFeedApi by unusedApi<SocialFeedApi>() {
        override suspend fun post(id: Long, preview: Boolean?): SocialPostResponse {
            if (gone) throw HttpException(Response.error<Unit>(HTTP_NOT_FOUND,
                """{"code":"RESOURCE_UNAVAILABLE"}""".toResponseBody()))

            if (offline) throw IOException("offline")

            return this@PostViewModelTestBase.post.withoutPublication()
        }

        override suspend fun reveal(id: Long): SocialPostResponse {
            calls += PostAction.Read(id, true)

            if (offline) throw IOException("offline")

            return post.copy(reacted = stored)
        }
    }

    private val conversation = object : PostConversationApi by unusedApi<PostConversationApi>() {
        override suspend fun react(id: Long, reveal: Boolean?): SocialPostResponse {
            stored = true

            throw IOException("offline")
        }

        override suspend fun replies(id: Long, reveal: Boolean?, cursor: String?, limit: Int?):
            CursorPageResponseSocialReplyResponse {
            calls += PostAction.Replies(id, reveal == true, cursor)
            olderReplies?.await()

            return when {
                offline -> throw IOException("offline")
                laterPage && cursor == null -> CursorPageResponseSocialReplyResponse(newest + received, "older")
                laterPage -> CursorPageResponseSocialReplyResponse(listOf(reply.copy(id = 9)), null)
                else -> CursorPageResponseSocialReplyResponse(if (stored) listOf(reply) else emptyList(), null)
            }
        }

        override suspend fun removeReply(id: Long, replyId: Long) {
            removedReplies += replyId
        }

        override suspend fun reply(id: Long, socialReplyRequest: SocialReplyRequest, reveal: Boolean?,
            idempotencyKey: String?): SocialReplyResponse {
            val key = requireNotNull(idempotencyKey)
            val replay = key in submissionKeys
            submissionKeys += key
            answer?.await()

            if (replay || answer != null) return this@PostViewModelTestBase.reply

            calls += PostAction.Reply(id, reveal == true, socialReplyRequest.body)
            stored = true

            throw IOException("offline")
        }
    }

    private val safety = object : MemberSafetyApi by unusedApi<MemberSafetyApi>() {
        override suspend fun reportReply(id: Long, replyId: Long, socialReportRequest: SocialReportRequest) {
            reportedReplies += replyId to socialReportRequest.reasonCode
        }
    }

    protected val members = MemberApiFixture()
    protected val withdrawals = mutableListOf<Long>()
    private val publication = object : SocialPublicationApi by unusedApi<SocialPublicationApi>() {
        override suspend fun withdraw(id: Long) {
            withdrawals += id
        }
    }

    protected val pins = mutableListOf<Long>()
    private val profiles = object : MemberProfileApi by unusedApi<MemberProfileApi>() {
        override suspend fun pin(pinnedPostRequest: PinnedPostRequest): SocialPreferencesResponse {
            pins += pinnedPostRequest.postId

            return SocialPreferencesResponse(privateProfile = false, shareLibrary = false, sharedShelfIds = emptyList(),
                showcaseNovelIds = emptyList(), showComments = false, showStats = false, accent = null,
                pinnedPostId = pinnedPostRequest.postId, spoilers = SpoilerMode.READING)
        }
    }

    protected val hides = mutableListOf<Pair<Long, Boolean>>()
    private val moderation = object : PostModerationApi by unusedApi<PostModerationApi>() {
        override suspend fun hide(id: Long) {
            hides += id to true
        }

        override suspend fun unhide(id: Long) {
            hides += id to false
        }
    }

    protected val posts = SocialPublicationRepository(feed, conversation, publication, safety, moderation)
    protected val drafts by lazy {
        LocalDraftStore(CoroutineScope(dispatcher.dispatcher), { folder.root }) { 1L }.open()
    }

    protected val model by lazy { PostViewModel(posts, members.relationships, drafts = drafts,
        members = MemberRepository(profiles, unusedApi())) }
}
