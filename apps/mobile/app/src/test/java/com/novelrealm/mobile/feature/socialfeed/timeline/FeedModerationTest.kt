package com.novelrealm.mobile.feature.socialfeed.timeline

import com.novelrealm.mobile.R
import com.novelrealm.client.api.PostConversationApi
import com.novelrealm.client.api.PostModerationApi
import com.novelrealm.client.api.SocialFeedApi
import com.novelrealm.client.model.CursorPageResponseSocialPostResponse
import com.novelrealm.client.model.CursorPageResponseSocialReplyResponse
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.client.model.SocialReplyResponse
import com.novelrealm.mobile.core.data.account.MemberApiFixture
import com.novelrealm.mobile.core.data.account.MemberCommand
import com.novelrealm.mobile.core.data.composer.ComposerRepository
import com.novelrealm.mobile.core.data.composer.PostDraftStore
import com.novelrealm.mobile.core.data.outbox.OutboxServers
import com.novelrealm.mobile.core.data.outbox.PostOutboxRepository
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
    private val reply = SocialReplyResponse(kept.author, "Reply", 15L, false, post.publishedAt, false)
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

    private val conversation = object : PostConversationApi by unusedApi() {
        override suspend fun replies(id: Long, reveal: Boolean?, cursor: String?, limit: Int?):
            CursorPageResponseSocialReplyResponse {
            waiting?.await()

            return CursorPageResponseSocialReplyResponse(listOf(reply), null)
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

    private val publications = SocialPublicationRepository(feed, conversation, unusedApi(), unusedApi(), moderation)
    private val detail by lazy { PostViewModel(publications, members.relationships) }

    private fun loaded(community: Boolean): FeedViewModel {
        val outbox = PostOutboxRepository(CoroutineScope(dispatcher.dispatcher),
            PostDraftStore(folder.root, { null }, "outbox"),
            OutboxServers(ComposerRepository(unusedApi(), unusedApi()), publications))

        return FeedViewModel(SocialFeedRepository(feed, community), publications, members.relationships,
            members.members, outbox).apply { onAction(FeedAction.Refresh) }
    }

    @Test
    fun hidingFromThePostPageUpdatesBothTabsOnlyAfterSuccess() {
        val following = loaded(false)
        val community = loaded(true)
        val action = PostAction.Moderate(post, PostModeration.Hide)
        offline = true
        detail.onAction(action)

        assertEquals(rows, following.uiState.value.visible)
        assertEquals(rows, community.uiState.value.visible)

        offline = false
        detail.onAction(action)

        assertEquals(listOf(kept), following.uiState.value.visible)
        assertEquals(listOf(kept), community.uiState.value.visible)
    }

    @Test
    fun aHideTheServerDidNotTakeSaysWhyAndTriesAgainFromTheFil() {
        val tab = loaded(false)
        offline = true
        tab.onAction(FeedAction.Hide(post))

        val notice = tab.uiState.value.shownNotices.single()
        assertEquals(UiText.Resource(R.string.error_network_unreachable_message), notice.message)
        assertEquals(UiText.Resource(R.string.common_retry), notice.actionLabel)
        assertEquals(rows, tab.uiState.value.visible)

        offline = false
        tab.onAction(FeedAction.Noticed(notice.id, NrNoticeResult.Performed))

        assertEquals(listOf(kept), tab.uiState.value.visible)
    }

    @Test
    fun hidingAPostThatIsGoneOffersNoOtherTry() {
        val tab = loaded(false)
        refusal = HttpException(Response.error<Unit>(HTTP_NOT_FOUND, "".toResponseBody()))
        tab.onAction(FeedAction.Hide(post))

        val notice = tab.uiState.value.shownNotices.single()
        assertEquals(UiText.Resource(R.string.error_api_resource_gone), notice.message)
        assertEquals(null, notice.actionLabel)
    }

    @Test
    fun undoRestoresAHiddenPostToTheFeed() {
        val tab = loaded(false)
        tab.onAction(FeedAction.Hide(post))

        assertEquals(listOf(post.id), hidden)
        assertEquals(listOf(kept), tab.uiState.value.visible)

        val notice = tab.uiState.value.shownNotices.single()

        assertEquals(UiText.Resource(R.string.common_undo), notice.actionLabel)
        tab.onAction(FeedAction.Noticed(notice.id, NrNoticeResult.Performed))

        assertEquals(emptyList<Long>(), hidden)
        assertEquals(rows, tab.uiState.value.visible)
        assertEquals(emptyList<Any>(), tab.uiState.value.shownNotices)
    }

    @Test
    fun mutingAnAuthorImmediatelyRemovesTheirPostsWithoutASuccessNotice() {
        val tab = loaded(false)
        tab.onAction(FeedAction.Mute(post))

        assertEquals(setOf(post.author.id), tab.uiState.value.silenced)
        assertEquals(listOf(kept), tab.uiState.value.visible)
        assertEquals(emptyList<Any>(), tab.uiState.value.shownNotices)
    }

    @Test
    fun confirmingABlockRemovesTheAuthorsPostsWithoutAnotherNotice() {
        rows = listOf(arrival, kept, post)

        val tab = loaded(false)
        tab.onAction(FeedAction.AskBlock(arrival))
        assertEquals(BlockPrompt(arrival.author.id, arrival.author.pseudo), tab.uiState.value.blocking)

        tab.onAction(FeedAction.Block)

        assertEquals(null, tab.uiState.value.blocking)
        assertEquals(listOf(kept), tab.uiState.value.visible)
        assertEquals(emptyList<Any>(), tab.uiState.value.shownNotices)
    }

    @Test
    fun retryAfterLosingTheMuteResponseNotifiesEveryLoadedTab() {
        val tab = loaded(false)
        val community = loaded(true)
        val mute = PostAction.Moderate(post, PostModeration.Mute)
        members.muteFailure = IOException("lost confirmation")
        detail.onAction(mute)

        assertTrue(members.muted)
        assertEquals(rows, tab.uiState.value.visible)
        members.muteFailure = null
        detail.onAction(mute)

        assertEquals(listOf(kept), tab.uiState.value.visible)
        assertEquals(listOf(kept), community.uiState.value.visible)
    }

    @Test
    fun aRefusedBlockKeepsItsConfirmationOpenWithTheReasonUntilItIsCancelledOrGoesThrough() {
        val tab = loaded(false)
        members.blockFailure = IOException("offline")
        tab.onAction(FeedAction.AskBlock(post))
        tab.onAction(FeedAction.Block)

        val refused = BlockPrompt(post.author.id, post.author.pseudo,
            error = UiText.Resource(R.string.error_network_unreachable_message))
        assertEquals(refused, tab.uiState.value.blocking)
        assertEquals(rows, tab.uiState.value.visible)
        assertTrue(tab.uiState.value.shownNotices.isEmpty())

        members.blockFailure = null
        tab.onAction(FeedAction.Block)

        assertEquals(null, tab.uiState.value.blocking)
        assertEquals(listOf(kept), tab.uiState.value.visible)
    }

    @Test
    fun mutingDropsPendingPostsAndStaleResultsWhileUnmutingAllowsFreshData() = runTest {
        val tab = loaded(true)
        rows = listOf(arrival, post, kept)
        tab.onAction(FeedAction.Poll)
        assertEquals(listOf(arrival), tab.uiState.value.pending)

        waiting = CompletableDeferred()
        tab.onAction(FeedAction.Refresh)
        detail.onAction(PostAction.Moderate(post, PostModeration.Mute))
        assertTrue(tab.uiState.value.pending.isEmpty())
        waiting?.complete(Unit)

        assertEquals(listOf(kept), tab.uiState.value.visible)
        assertTrue(tab.uiState.value.pending.isEmpty())

        members.relationships.change(post.author.id, MemberCommand.Unmute)
        tab.onAction(FeedAction.Refresh)
        tab.onAction(FeedAction.ShowArrivals)
        assertEquals(rows, tab.uiState.value.visible)
    }

    @Test
    fun aHiddenPostInALateResponseDoesNotCreateAnArrival() {
        val tab = loaded(true)
        rows = listOf(arrival, post, kept)
        waiting = CompletableDeferred()
        tab.onAction(FeedAction.Poll)
        detail.onAction(PostAction.Moderate(arrival, PostModeration.Hide))
        waiting?.complete(Unit)

        assertTrue(tab.uiState.value.pending.isEmpty())
        assertEquals(listOf(post, kept), tab.uiState.value.visible)
    }

    @Test
    fun aBlockDuringRefreshCannotBringTheAuthorBack() {
        val tab = loaded(true)
        waiting = CompletableDeferred()
        tab.onAction(FeedAction.Refresh)
        detail.onAction(PostAction.Moderate(post, PostModeration.Block))
        waiting?.complete(Unit)

        assertEquals(listOf(kept), tab.uiState.value.visible)
        assertTrue(tab.uiState.value.pending.isEmpty())
    }

    @Test
    fun blockingFromTheProfileClosesThePreviousPostEvenWithRepliesInFlight() = runTest {
        detail.onAction(PostAction.Read(post.id, false))
        waiting = CompletableDeferred()
        detail.onAction(PostAction.Replies(post.id, false, null))

        members.relationships.change(post.author.id, MemberCommand.Block)
        waiting?.complete(Unit)

        assertEquals(PostModeration.Block, detail.uiState.value.removed)
        assertEquals(null, detail.uiState.value.post)
        assertTrue(detail.uiState.value.replies.isEmpty())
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
        detail.onAction(PostAction.Replies(post.id, false, null))
        assertEquals(listOf(reply), detail.uiState.value.replies)

        members.relationships.change(reply.author.id, MemberCommand.Block)

        assertEquals(null, detail.uiState.value.removed)
        assertEquals(post, detail.uiState.value.post)
        assertTrue(detail.uiState.value.replies.isEmpty())
    }

    @Test
    fun hidingThePostDoesNotWaitForSlowReplies() {
        val tab = loaded(true)
        detail.onAction(PostAction.Read(post.id, false))
        waiting = CompletableDeferred()
        detail.onAction(PostAction.Replies(post.id, false, null))
        assertTrue(detail.uiState.value.nextPage.loading)

        detail.onAction(PostAction.Moderate(post, PostModeration.Hide))
        assertEquals(PostModeration.Hide, detail.uiState.value.removed)
        assertEquals(listOf(kept), tab.uiState.value.visible)

        waiting?.complete(Unit)
        assertTrue(detail.uiState.value.replies.isEmpty())
    }
}
