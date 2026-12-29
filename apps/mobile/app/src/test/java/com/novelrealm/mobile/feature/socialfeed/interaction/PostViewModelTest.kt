package com.novelrealm.mobile.feature.socialfeed.interaction

import com.novelrealm.client.api.MemberProfileApi
import com.novelrealm.client.api.PostCommentApi
import com.novelrealm.client.api.PostConversationApi
import com.novelrealm.client.api.PostModerationApi
import com.novelrealm.client.api.SocialFeedApi
import com.novelrealm.client.api.SocialPublicationApi
import com.novelrealm.client.model.PageResponseChapterCommentResponse
import com.novelrealm.client.model.PinnedPostRequest
import com.novelrealm.client.model.SocialActorResponse
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.client.model.SocialPreferencesResponse
import com.novelrealm.client.model.SpoilerMode
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.account.MemberApiFixture
import com.novelrealm.mobile.core.data.account.MemberCommand
import com.novelrealm.mobile.core.data.account.MemberRepository
import com.novelrealm.mobile.core.data.composer.LocalDraftStore
import com.novelrealm.mobile.core.data.discussion.chapterComment
import com.novelrealm.mobile.core.data.discussion.chapterCommentPage
import com.novelrealm.mobile.core.data.publication.PostViewer
import com.novelrealm.mobile.core.data.publication.SocialPublicationRepository
import com.novelrealm.mobile.core.data.publication.socialPost
import com.novelrealm.mobile.core.data.publication.withoutPublication
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionAction
import com.novelrealm.mobile.core.ui.comment.thread.toThreadComment
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.unusedApi
import java.io.IOException
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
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
        assertNull(model.uiState.value.post?.content)
        assertEquals(listOf(reply.toThreadComment()), model.uiState.value.discussion.threads)

        comment(DiscussionAction.Delete(reply.id))

        comment(DiscussionAction.FinishRemoval(removalNotice(), undo = false))

        assertEquals(PostModeration.Delete, model.uiState.value.removed)
    }

    @Test
    fun confirmingTheLastReplyRemovalClosesTheThreadEvenWhenStagedBeforeWithdrawalFinished() {
        withdrawWithLastReplyPending()

        comment(DiscussionAction.FinishRemoval(removalNotice(), undo = false))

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

        comment(DiscussionAction.FinishRemoval(removalNotice(), undo = true))

        assertEquals(listOf(reply.toThreadComment()), model.uiState.value.discussion.threads)
        assertEquals(1L, model.uiState.value.post?.replyCount)
        assertEquals(emptyList<Long>(), removedReplies)
    }

    private fun withdrawWithLastReplyPending(failRead: Boolean = false) {
        showTheStoredReply()
        model.onAction(PostAction.Withdraw(post))
        comment(DiscussionAction.Delete(reply.id))

        offline = failRead
        confirmWithdrawal()

        assertEquals(true, model.uiState.value.post?.deleted)
        assertEquals(0L, model.uiState.value.withPendingRemovals().post?.replyCount)
        assertTrue(model.uiState.value.withPendingRemovals().discussion.threads.isEmpty())
        assertEquals(null, model.uiState.value.removed)
    }

    @Test
    fun failureToReadTheRemainingThreadDoesNotRestoreTheWithdrawnWords() {
        showTheStoredReply()
        offline = true
        model.onAction(PostAction.Withdraw(post))
        confirmWithdrawal()

        assertEquals(listOf(reply.toThreadComment()), model.uiState.value.discussion.threads)
        assertEquals(true, model.uiState.value.post?.deleted)
        assertEquals(null, model.uiState.value.post?.content)
    }

    private fun confirmWithdrawal() {
        val notice = model.uiState.value.deleting.single().notice
        model.onAction(PostAction.ResolveWithdrawal(notice.id, undo = false))
    }

    @Test
    fun aRevealAppliesOnlyToTheSameVersionOfThePost() {
        val read = PostAction.Read(post.id, true)
        repeatAfterFailure(read)
        assertEquals(listOf(read, read), calls)

        val polled = post.copy(spoilerHidden = true, content = null, reactionCount = 2)
        val revealed = model.uiState.value.updated(polled, reveal = false)
        assertEquals(post.copy(reactionCount = 2), revealed.post)

        val changed = revealed.updated(polled.copy(updatedAt = "later"), reveal = false)
        assertNull(changed.post?.content)
        assertEquals(false, changed.open)
    }

    @Test
    fun aWithdrawalWhileReadingClearsThePostAndComments() {
        showTheStoredReply()
        gone = true
        model.onAction(PostAction.Poll)

        val page = model.uiState.value
        assertNull(page.post)
        assertNull(page.failed)
        assertTrue(page.discussion.threads.isEmpty())
        assertEquals(UiText.Resource(R.string.error_api_resource_unavailable), page.error)
    }

    @Test
    fun theTappedFeedRowIsAvailableOnceOfflineAndNeverAfterSignOut() {
        viewer.preview(post)
        model.onAction(PostAction.Read(post.id, false))

        assertEquals(post, model.uiState.value.post)
        assertEquals(post.replyCount, model.uiState.value.withPendingRemovals().discussion.total)
        assertEquals(PostAction.Read(post.id, false), model.uiState.value.failed)
        assertNull(viewer.takePreview(post.id))

        viewer.preview(post)
        viewer.onSessionEnded()
        assertNull(viewer.takePreview(post.id))
    }

    @Test
    fun aFailedRefreshLeavesThePostAndDiscussionInPlace() {
        showTheStoredReply()
        offline = true
        model.onAction(PostAction.Refresh)

        val page = model.uiState.value
        assertEquals(post.copy(reacted = true), page.post)
        assertEquals(listOf(reply.toThreadComment()), page.discussion.threads)
        assertEquals(PostAction.Refresh, page.failed)
    }

    private fun removalNotice() = model.uiState.value.discussion.removals.single().notice.id

    private fun comment(action: DiscussionAction) = model.onAction(PostAction.Comment(action))

    @Test
    fun mutingAMemberTakesTheirRepliesAwayAndKeepsTheirPostOpen() = runTest {
        showTheStoredReply()

        members.relationships.change(actor.id, MemberCommand.Mute)

        assertTrue(model.uiState.value.withPendingRemovals().discussion.threads.isEmpty())
        assertEquals(0L, model.uiState.value.withPendingRemovals().post?.replyCount)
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
        assertEquals(listOf(reply.toThreadComment()), model.uiState.value.discussion.threads)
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
        viewer.preview(post)
        model.onAction(PostAction.Read(post.id, false))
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
    protected val reply = chapterComment(15, "draft").copy(mine = true, pseudo = actor.pseudo, userId = actor.id)
    protected val calls = mutableListOf<PostAction>()
    protected var offline = true
    protected var gone = false
    protected var stored = false
    protected val removedReplies = mutableListOf<Long>()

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
    }

    private val comments = object : PostCommentApi by unusedApi() {
        override suspend fun list(id: Long, sort: String?, page: Int?, size: Int?, reveal: Boolean?):
            PageResponseChapterCommentResponse {
            if (offline) throw IOException("offline")

            val shown = listOfNotNull(reply.takeIf { stored && removedReplies.isEmpty() })

            return chapterCommentPage(shown, total = shown.size.toLong())
        }

        override suspend fun delete(id: Long) {
            removedReplies += id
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

    protected val posts = SocialPublicationRepository(feed, conversation, publication, unusedApi(), moderation)
    protected val drafts by lazy {
        LocalDraftStore(CoroutineScope(dispatcher.dispatcher), { folder.root }) { 1L }.open()
    }

    protected val viewer by lazy { PostViewer(members.relationships, MemberRepository(profiles, unusedApi())) }
    protected val model by lazy { PostViewModel(posts, viewer, postDiscussion(comments, drafts)) }
}
