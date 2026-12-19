package com.novelrealm.mobile.feature.socialfeed.timeline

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
import com.novelrealm.mobile.feature.socialfeed.interaction.PostAction
import com.novelrealm.mobile.feature.socialfeed.interaction.PostModeration
import com.novelrealm.mobile.feature.socialfeed.interaction.PostViewModel
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.unusedApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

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
    private val feed = object : SocialFeedApi by unusedApi() {
        override suspend fun post(id: Long): SocialPostResponse {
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

    private val moderation = object : PostModerationApi by unusedApi() {
        override suspend fun hide(id: Long) {
            if (offline) throw IOException("offline")
        }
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
        assertTrue(detail.uiState.value.busy)

        detail.onAction(PostAction.Moderate(post, PostModeration.Hide))
        assertEquals(PostModeration.Hide, detail.uiState.value.removed)
        assertEquals(listOf(kept), tab.uiState.value.visible)

        waiting?.complete(Unit)
        assertTrue(detail.uiState.value.replies.isEmpty())
    }
}
