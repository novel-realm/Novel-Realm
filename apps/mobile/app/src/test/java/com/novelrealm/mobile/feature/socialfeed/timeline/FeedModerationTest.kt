package com.novelrealm.mobile.feature.socialfeed.timeline

import com.novelrealm.mobile.R
import com.novelrealm.client.api.PostCommentApi
import com.novelrealm.client.api.PostModerationApi
import com.novelrealm.client.api.SocialFeedApi
import com.novelrealm.client.model.CursorPageResponseSocialPostResponse
import com.novelrealm.client.model.PageResponseChapterCommentResponse
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.data.discussion.chapterComment
import com.novelrealm.mobile.core.data.discussion.chapterCommentPage
import com.novelrealm.mobile.core.ui.comment.thread.toThreadComment
import com.novelrealm.mobile.feature.socialfeed.interaction.postDiscussion
import com.novelrealm.mobile.core.data.account.MemberApiFixture
import com.novelrealm.mobile.core.data.account.MemberCommand
import com.novelrealm.mobile.core.data.composer.ComposerRepository
import com.novelrealm.mobile.core.data.composer.PostDraftStore
import com.novelrealm.mobile.core.data.outbox.OutboxServers
import com.novelrealm.mobile.core.data.outbox.PostOutboxRepository
import com.novelrealm.mobile.core.data.publication.PostViewer
import com.novelrealm.mobile.core.data.publication.SocialFeedRepository
import com.novelrealm.mobile.core.data.publication.SocialPublicationRepository
import com.novelrealm.mobile.core.data.publication.socialPost
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeResult
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.feature.socialfeed.interaction.PostAction
import com.novelrealm.mobile.feature.socialfeed.interaction.PostModeration
import com.novelrealm.mobile.feature.socialfeed.interaction.PostViewModel
import com.novelrealm.mobile.core.ui.block.BlockPrompt
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.unusedApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.net.HttpURLConnection.HTTP_NOT_FOUND

class FeedModerationTest {
    @get:Rule val dispatcher = MainDispatcherRule()
    @get:Rule val folder = TemporaryFolder()

    private val members = MemberApiFixture()
    private val post = socialPost(2)
    private val kept = socialPost(1).copy(author = post.author.copy(id = 9))
    private val arrival = post.copy(id = 3)
    private var rows = listOf(post, kept)
    private val reply = chapterComment(15, "Reply").copy(userId = kept.author.id)
    private var waiting: CompletableDeferred<Unit>? = null
    private var offline = false
    private var refusal: HttpException? = null
    private val feed = object : SocialFeedApi by unusedApi() {
        override suspend fun post(id: Long, preview: Boolean?): SocialPostResponse {
            waiting?.await()

            return this@FeedModerationTest.post.copy(replyCount = 1)
        }

        override suspend fun feed(scope: SocialFeedApi.ScopeFeed?, cursor: String?, limit: Int?):
            CursorPageResponseSocialPostResponse {
            waiting?.await()

            return CursorPageResponseSocialPostResponse(rows, null)
        }
    }

    private var commentsWaiting: CompletableDeferred<Unit>? = null
    private val comments = object : PostCommentApi by unusedApi() {
        override suspend fun list(id: Long, sort: String?, page: Int?, size: Int?, reveal: Boolean?):
            PageResponseChapterCommentResponse {
            commentsWaiting?.await()

            return chapterCommentPage(listOf(reply), total = 1)
        }
    }

    private val hidden = mutableListOf<Long>()
    private val moderation = object : PostModerationApi by unusedApi() {
        override suspend fun hide(id: Long) {
            if (offline) throw IOException("offline")

            refusal?.let { throw it }
            hidden += id
        }

        override suspend fun unhide(id: Long) { hidden.remove(id) }
    }

    private val publications = SocialPublicationRepository(feed, unusedApi(), unusedApi(), unusedApi(), moderation)
    private val detail by lazy {
        PostViewModel(publications, PostViewer(members.relationships, members.members), postDiscussion(comments))
    }

    private fun loaded(): FeedViewModel {
        val outbox = PostOutboxRepository(CoroutineScope(dispatcher.dispatcher),
            PostDraftStore(folder.root, { null }, "outbox"),
            OutboxServers(ComposerRepository(unusedApi(), unusedApi()), publications))

        return FeedViewModel(SocialFeedRepository(feed), publications,
            PostViewer(members.relationships, members.members), outbox).apply { onAction(FeedAction.Refresh) }
    }

    @Test
    fun hidingFromThePostPageUpdatesTheFeedOnlyAfterSuccess() {
        val timeline = loaded()
        val action = PostAction.Moderate(post, PostModeration.Hide)
        offline = true
        detail.onAction(action)

        assertEquals(rows, timeline.uiState.value.visible)

        offline = false
        detail.onAction(action)

        assertEquals(listOf(kept), timeline.uiState.value.visible)
    }

    @Test
    fun aHideTheServerDidNotTakeSaysWhyAndTriesAgainFromTheFil() {
        val timeline = loaded()
        offline = true
        timeline.onAction(FeedAction.Hide(post))

        val notice = timeline.uiState.value.shownNotices.single()
        assertEquals(UiText.Resource(R.string.error_network_unreachable_message), notice.message)
        assertEquals(UiText.Resource(R.string.common_retry), notice.actionLabel)
        assertEquals(rows, timeline.uiState.value.visible)

        offline = false
        timeline.onAction(FeedAction.Noticed(notice.id, NrNoticeResult.Performed))

        assertEquals(listOf(kept), timeline.uiState.value.visible)
    }

    @Test
    fun hidingAPostThatIsGoneOffersNoOtherTry() {
        val timeline = loaded()
        refusal = HttpException(Response.error<Unit>(HTTP_NOT_FOUND, "".toResponseBody()))
        timeline.onAction(FeedAction.Hide(post))

        val notice = timeline.uiState.value.shownNotices.single()
        assertEquals(UiText.Resource(R.string.error_api_resource_gone), notice.message)
        assertEquals(null, notice.actionLabel)
    }

    @Test
    fun undoRestoresAHiddenPostToTheFeed() {
        val timeline = loaded()
        timeline.onAction(FeedAction.Hide(post))

        assertEquals(listOf(post.id), hidden)
        assertEquals(listOf(kept), timeline.uiState.value.visible)

        val notice = timeline.uiState.value.shownNotices.single()

        assertEquals(UiText.Resource(R.string.common_undo), notice.actionLabel)
        timeline.onAction(FeedAction.Noticed(notice.id, NrNoticeResult.Performed))

        assertEquals(emptyList<Long>(), hidden)
        assertEquals(rows, timeline.uiState.value.visible)
        assertEquals(emptyList<Any>(), timeline.uiState.value.shownNotices)
    }

    @Test
    fun blockingAfterARevealDropsTheWordsAndAnOlderResponseCannotUnveilThem() = runTest {
        val marked = post.copy(spoiler = true)
        rows = listOf(marked, kept)

        val timeline = loaded()

        timeline.onAction(FeedAction.Reveal(marked))
        assertEquals(marked, timeline.uiState.value.revealed[marked.id])

        members.relationships.change(marked.author.id, MemberCommand.Block)
        timeline.onAction(FeedAction.Reveal(marked))

        assertTrue(timeline.uiState.value.revealed.isEmpty())
        assertEquals(listOf(kept), timeline.uiState.value.visible)
    }

    @Test
    fun mutingAnAuthorImmediatelyRemovesTheirPostsWithoutASuccessNotice() {
        val timeline = loaded()
        timeline.onAction(FeedAction.Mute(post))

        assertEquals(setOf(post.author.id), timeline.uiState.value.silenced)
        assertEquals(listOf(kept), timeline.uiState.value.visible)
        assertEquals(emptyList<Any>(), timeline.uiState.value.shownNotices)
    }

    @Test
    fun confirmingABlockRemovesTheAuthorsPostsWithoutAnotherNotice() {
        rows = listOf(arrival, kept, post)

        val timeline = loaded()
        timeline.onAction(FeedAction.AskBlock(arrival))
        assertEquals(BlockPrompt(arrival.author.id, arrival.author.pseudo), timeline.uiState.value.blocking)

        timeline.onAction(FeedAction.Block)

        assertEquals(null, timeline.uiState.value.blocking)
        assertEquals(listOf(kept), timeline.uiState.value.visible)
        assertEquals(emptyList<Any>(), timeline.uiState.value.shownNotices)
    }

    @Test
    fun retryAfterLosingTheMuteResponseUpdatesTheFeed() {
        val timeline = loaded()
        val mute = PostAction.Moderate(post, PostModeration.Mute)
        members.muteFailure = IOException("lost confirmation")
        detail.onAction(mute)

        assertTrue(members.muted)
        assertEquals(rows, timeline.uiState.value.visible)
        members.muteFailure = null
        detail.onAction(mute)

        assertEquals(listOf(kept), timeline.uiState.value.visible)
    }

    @Test
    fun aRefusedBlockKeepsItsConfirmationOpenWithTheReasonUntilItIsCancelledOrGoesThrough() {
        val timeline = loaded()
        members.blockFailure = IOException("offline")
        timeline.onAction(FeedAction.AskBlock(post))
        timeline.onAction(FeedAction.Block)

        val refused = BlockPrompt(post.author.id, post.author.pseudo,
            error = UiText.Resource(R.string.error_network_unreachable_message))
        assertEquals(refused, timeline.uiState.value.blocking)
        assertEquals(rows, timeline.uiState.value.visible)
        assertTrue(timeline.uiState.value.shownNotices.isEmpty())

        members.blockFailure = null
        timeline.onAction(FeedAction.Block)

        assertEquals(null, timeline.uiState.value.blocking)
        assertEquals(listOf(kept), timeline.uiState.value.visible)
    }

    @Test
    fun mutingDropsPendingPostsAndStaleResultsWhileUnmutingAllowsFreshData() = runTest {
        val timeline = loaded()
        rows = listOf(arrival, post, kept)
        timeline.onAction(FeedAction.Poll)
        assertEquals(listOf(arrival), timeline.uiState.value.pending)

        waiting = CompletableDeferred()
        timeline.onAction(FeedAction.Refresh)
        detail.onAction(PostAction.Moderate(post, PostModeration.Mute))
        assertTrue(timeline.uiState.value.pending.isEmpty())
        waiting?.complete(Unit)

        assertEquals(listOf(kept), timeline.uiState.value.visible)
        assertTrue(timeline.uiState.value.pending.isEmpty())

        members.relationships.change(post.author.id, MemberCommand.Unmute)
        timeline.onAction(FeedAction.Refresh)
        timeline.onAction(FeedAction.ShowArrivals)
        assertEquals(rows, timeline.uiState.value.visible)
    }

    @Test
    fun aHiddenPostInALateResponseDoesNotCreateAnArrival() {
        val timeline = loaded()
        rows = listOf(arrival, post, kept)
        waiting = CompletableDeferred()
        timeline.onAction(FeedAction.Poll)
        detail.onAction(PostAction.Moderate(arrival, PostModeration.Hide))
        waiting?.complete(Unit)

        assertTrue(timeline.uiState.value.pending.isEmpty())
        assertEquals(listOf(post, kept), timeline.uiState.value.visible)
    }

    @Test
    fun aBlockDuringRefreshCannotBringTheAuthorBack() {
        val timeline = loaded()
        waiting = CompletableDeferred()
        timeline.onAction(FeedAction.Refresh)
        detail.onAction(PostAction.Moderate(post, PostModeration.Block))
        waiting?.complete(Unit)

        assertEquals(listOf(kept), timeline.uiState.value.visible)
        assertTrue(timeline.uiState.value.pending.isEmpty())
    }

    @Test
    fun blockingFromTheProfileClosesThePreviousPostEvenWithRepliesInFlight() = runTest {
        waiting = CompletableDeferred()
        commentsWaiting = waiting
        detail.onAction(PostAction.Read(post.id, false))

        members.relationships.change(post.author.id, MemberCommand.Block)
        waiting?.complete(Unit)

        assertEquals(PostModeration.Block, detail.uiState.value.removed)
        assertEquals(null, detail.uiState.value.post)
        assertTrue(detail.uiState.value.discussion.threads.isEmpty())
    }

    @Test
    fun aBlockDuringTheInitialReadRejectsTheLatePost() = runTest {
        waiting = CompletableDeferred()
        detail.onAction(PostAction.Read(post.id, false))
        members.relationships.change(post.author.id, MemberCommand.Block)
        waiting?.complete(Unit)

        assertEquals(PostModeration.Block, detail.uiState.value.removed)
        assertEquals(null, detail.uiState.value.post)
    }

    @Test
    fun blockingTheAuthorOfAReplyLeavesThePostOpenWithoutTheirReply() = runTest {
        detail.onAction(PostAction.Read(post.id, false))
        assertEquals(listOf(reply.toThreadComment()), detail.uiState.value.discussion.threads)

        members.relationships.change(requireNotNull(reply.userId), MemberCommand.Block)

        assertEquals(null, detail.uiState.value.removed)
        assertEquals(post, detail.uiState.value.post)
        assertTrue(detail.uiState.value.discussion.threads.isEmpty())
    }

    @Test
    fun hidingThePostDoesNotWaitForSlowReplies() {
        val timeline = loaded()
        waiting = CompletableDeferred()
        commentsWaiting = waiting
        detail.onAction(PostAction.Read(post.id, false))
        assertTrue(detail.uiState.value.discussion.isLoading)

        detail.onAction(PostAction.Moderate(post, PostModeration.Hide))
        assertEquals(PostModeration.Hide, detail.uiState.value.removed)
        assertEquals(listOf(kept), timeline.uiState.value.visible)

        waiting?.complete(Unit)
        assertTrue(detail.uiState.value.discussion.threads.isEmpty())
    }
}
