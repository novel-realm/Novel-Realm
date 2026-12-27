package com.novelrealm.mobile.feature.socialfeed.timeline

import com.novelrealm.client.model.CursorPageResponseSocialPostResponse
import com.novelrealm.client.model.SocialPostKind
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.composer.PostDraft
import com.novelrealm.mobile.core.data.outbox.OutboxPost
import com.novelrealm.mobile.core.data.publication.PostViewer
import com.novelrealm.mobile.core.data.publication.PostChange
import com.novelrealm.mobile.core.data.publication.socialPost
import com.novelrealm.mobile.core.data.publication.withoutPublication
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeResult
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.testing.MainDispatcherRule
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import com.novelrealm.client.api.PostConversationApi
import com.novelrealm.client.api.SocialFeedApi
import com.novelrealm.client.api.SocialPublicationApi
import com.novelrealm.client.model.CreateSocialPostRequest
import com.novelrealm.mobile.core.data.account.MemberApiFixture
import com.novelrealm.mobile.core.data.composer.ComposerRepository
import com.novelrealm.mobile.core.data.composer.PostDraftStore
import com.novelrealm.mobile.core.data.outbox.OutboxServers
import com.novelrealm.mobile.core.data.outbox.PostOutboxRepository
import com.novelrealm.mobile.core.data.publication.SocialFeedRepository
import com.novelrealm.mobile.core.data.publication.SocialPublicationRepository
import com.novelrealm.mobile.testing.unusedApi
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope

class FeedViewModelTest {
    @get:Rule val dispatcher = MainDispatcherRule()
    @get:Rule val folder = TemporaryFolder()

    private val testbed by lazy { FeedTestbed(dispatcher.dispatcher, folder.root) }

    @Test
    fun liftingALocalMarkCarriesTheRevealIntoThePostWithoutFetchingItAgain() {
        val post = socialPost(2, text = "Ending").copy(spoiler = true)
        val model = testbed.loaded(post)

        model.onAction(FeedAction.Reveal(post))

        assertEquals(post, model.uiState.value.revealed[post.id])
        assertEquals(emptyList<Long>(), testbed.reveals)
    }

    @Test
    fun twoTapsAskTheServerOnceAndLiftBothTheGateAndTheMark() {
        val post = socialPost(2, text = "Ending").copy(spoiler = true)
        val gate = post.copy(content = null, spoilerHidden = true)
        val model = testbed.loaded(gate)

        repeat(2) { model.onAction(FeedAction.Reveal(gate)) }

        assertEquals(listOf(gate), model.uiState.value.visible)
        assertEquals(listOf(2L), testbed.reveals)

        testbed.answer.complete(post)

        assertEquals(listOf(post), model.uiState.value.visible)
        assertEquals(post, model.uiState.value.revealed[post.id])
    }

    @Test
    fun aQuickTapOnAHeartDrawnBeforeTheRefusalLeavesItAsTheServerKeptIt() {
        val post = socialPost(5).copy(reacted = false, reactionCount = 3)
        val model = testbed.loaded(post)

        model.onAction(FeedAction.React(post))
        model.onAction(FeedAction.React(post.copy(reacted = true, reactionCount = 4)))

        assertEquals(listOf(post), model.uiState.value.visible)
    }

    @Test
    fun aRefusedDeletionBringsThePostBackWithTheReasonAndTriesAgain() {
        val post = socialPost(5).copy(mine = true)
        val model = testbed.loaded(post)
        testbed.withdrawal = IOException("offline")
        model.withdraw(post)

        val refused = model.uiState.value
        testbed.withdrawal = null
        model.onAction(FeedAction.Noticed(refused.shownNotices.single().id, NrNoticeResult.Performed))

        assertEquals(listOf(post), refused.visible)
        assertEquals(UiText.Resource(R.string.error_network_unreachable_message), refused.shownNotices.single().message)
        assertEquals(UiText.Resource(R.string.common_retry), refused.shownNotices.single().actionLabel)
        assertEquals(listOf(5L), testbed.withdrawn)
        assertEquals(emptyList<Any>(), model.uiState.value.visible)
    }

    @Test
    fun aPostTheServerTookShowsOnTopAndOnlyOneWrittenInTheComposerMovesTheList() {
        val model = testbed.loaded(socialPost(1))
        val note = socialPost(2).copy(mine = true)
        val review = socialPost(3, kind = SocialPostKind.REVIEW).copy(mine = true)

        testbed.publications.announce(PostChange.Published(note))
        testbed.publications.announce(PostChange.Published(review))

        assertEquals(listOf(3L, 2L, 1L), model.uiState.value.posts.map { it.id })
        assertEquals(note.id, model.uiState.value.sentId)
    }

    @Test
    fun withdrawingKeepsTheDiscussionEvenWhenItsFirstReplyArrivedDuringUndo() {
        val original = socialPost(5, text = "My words").copy(mine = true)
        val page = CursorPageResponseSocialPostResponse(listOf(original), null)
        val delayed = CompletableDeferred<CursorPageResponseSocialPostResponse>()
        var calls = 0
        val model = testbed.model { if (++calls == 1) page else delayed.await() }

        model.onAction(FeedAction.Refresh)
        model.onAction(FeedAction.Poll)
        model.onAction(FeedAction.Delete(original))

        val marker = original.withoutPublication().copy(replyCount = 1)
        testbed.remaining = marker

        model.onAction(FeedAction.Noticed(model.uiState.value.shownNotices.single().id, NrNoticeResult.Dismissed))
        delayed.complete(page)

        assertEquals(listOf(marker), model.uiState.value.visible)
        assertEquals(listOf(5L), testbed.withdrawn)
    }

    @Test
    fun aDeletedPostLeavesAtOnceAndReachesTheServerOnlyOnceItsUndoIsDismissed() {
        val kept = socialPost(4).copy(mine = true)
        val gone = socialPost(5).copy(mine = true)
        val model = testbed.loaded(gone, kept)

        model.onAction(FeedAction.Delete(gone))

        val undone = model.uiState.value.shownNotices.single()
        model.onAction(FeedAction.Noticed(undone.id, NrNoticeResult.Performed))
        model.onAction(FeedAction.Delete(gone))

        val removed = model.uiState.value.visible
        model.onAction(FeedAction.Noticed(model.uiState.value.shownNotices.single().id, NrNoticeResult.Dismissed))

        assertEquals(UiText.Resource(R.string.common_undo), undone.actionLabel)
        assertEquals(listOf(kept), removed)
        assertEquals(listOf(5L), testbed.withdrawn)
        assertEquals(emptyList<Any>(), model.uiState.value.shownNotices)
    }

    @Test
    fun aFailedPostGivenUpLeavesAtOnceAndIsOnlyForgottenOnceItsUndoIsDismissed() {
        val model = testbed.loaded()
        val failed = PostDraft(text = "Un long texte")
        testbed.outbox.send(failed)

        model.onAction(FeedAction.AbandonOutbox(failed.key))

        val hidden = model.uiState.value.shownOutbox
        model.onAction(FeedAction.Noticed(model.uiState.value.shownNotices.single().id, NrNoticeResult.Performed))

        val restored = model.uiState.value.shownOutbox.map { it.draft }
        model.onAction(FeedAction.AbandonOutbox(failed.key))
        model.onAction(FeedAction.Noticed(model.uiState.value.shownNotices.single().id, NrNoticeResult.Dismissed))

        assertEquals(emptyList<OutboxPost>(), hidden)
        assertEquals(listOf(failed), restored)
        assertEquals(emptyList<OutboxPost>(), testbed.outbox.posts.value)
        assertEquals(emptyList<Any>(), model.uiState.value.shownNotices)
    }

    @Test
    fun aPostTakenWithAnUnreadableAnswerReloadsTheFeedAndLeadsToIt() {
        val online = socialPost(6).copy(mine = true)
        val model = testbed.loaded(online)
        testbed.publishing = SerializationException("newer contract")
        testbed.outbox.send(PostDraft(text = "En ligne"))

        assertEquals(online.id, model.uiState.value.sentId)
        assertEquals(emptyList<OutboxPost>(), model.uiState.value.shownOutbox)
    }

    private fun FeedViewModel.withdraw(post: SocialPostResponse) {
        onAction(FeedAction.Delete(post))
        onAction(FeedAction.Noticed(uiState.value.deleting.single().notice.id, NrNoticeResult.Dismissed))
    }
}

internal class FeedTestbed(private val dispatcher: CoroutineDispatcher, private val root: File) {
    val scopes = mutableListOf<SocialFeedApi.ScopeFeed?>()
    val reveals = mutableListOf<Long>()
    val answer = CompletableDeferred<SocialPostResponse>()
    val withdrawn = mutableListOf<Long>()
    var remaining: SocialPostResponse? = null
    var withdrawal: Exception? = null
    var publishing: Exception = IOException("offline")
    lateinit var outbox: PostOutboxRepository
        private set
    lateinit var publications: SocialPublicationRepository
        private set

    fun loaded(vararg posts: SocialPostResponse) =
        model { CursorPageResponseSocialPostResponse(posts.toList(), null) }.apply { onAction(FeedAction.Refresh) }

    fun model(page: suspend (String?) -> CursorPageResponseSocialPostResponse): FeedViewModel {
        val feed = object : SocialFeedApi by unusedApi<SocialFeedApi>() {
            override suspend fun feed(scope: SocialFeedApi.ScopeFeed?, cursor: String?, limit: Int?) =
                page(cursor).also { scopes += scope }

            override suspend fun reveal(id: Long): SocialPostResponse {
                reveals += id

                return answer.await()
            }

            override suspend fun post(id: Long, preview: Boolean?): SocialPostResponse =
                remaining ?: throw IOException("offline")
        }

        val publication = object : SocialPublicationApi by unusedApi<SocialPublicationApi>() {
            override suspend fun withdraw(id: Long) {
                withdrawal?.let { throw it }
                withdrawn += id
            }

            override suspend fun publish(idempotencyKey: String, createSocialPostRequest: CreateSocialPostRequest):
                SocialPostResponse = throw publishing
        }

        val scope = CoroutineScope(dispatcher)
        val conversation = object : PostConversationApi by unusedApi<PostConversationApi>() {
            override suspend fun react(id: Long, reveal: Boolean?): SocialPostResponse = throw IOException("offline")
        }

        publications = SocialPublicationRepository(feed, conversation, publication, unusedApi(), unusedApi())
        outbox = PostOutboxRepository(scope, PostDraftStore(root, { "7" }, "outbox"),
            OutboxServers(ComposerRepository(unusedApi(), unusedApi()), publications))
        val members = MemberApiFixture()

        return FeedViewModel(SocialFeedRepository(feed), publications,
            PostViewer(members.relationships, members.members), outbox)
    }
}
