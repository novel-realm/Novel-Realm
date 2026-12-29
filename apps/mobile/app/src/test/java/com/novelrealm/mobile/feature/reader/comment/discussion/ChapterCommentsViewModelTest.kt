package com.novelrealm.mobile.feature.reader.comment.discussion

import app.cash.turbine.test
import com.novelrealm.client.model.ChapterCommentResponse
import com.novelrealm.client.model.CommentCountResponse
import com.novelrealm.client.model.CommentReactionsResponse
import com.novelrealm.client.model.CommentVotesResponse
import com.novelrealm.client.model.EmojiTallyResponse
import com.novelrealm.client.model.GifAvailabilityResponse
import com.novelrealm.client.model.NotificationReadResponse
import com.novelrealm.client.model.SourceKind
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.account.userRepository
import com.novelrealm.mobile.core.data.discussion.CommentRepository
import com.novelrealm.mobile.core.data.discussion.DiscussionComposerStore
import com.novelrealm.mobile.core.data.discussion.DiscussionUpdatesRepository
import com.novelrealm.mobile.core.data.discussion.FakeChapterCommentApi
import com.novelrealm.mobile.core.data.discussion.FakeChapterCommentFeedbackApi
import com.novelrealm.mobile.core.data.discussion.FakeGifApi
import com.novelrealm.mobile.core.data.discussion.GifRepository
import com.novelrealm.mobile.core.data.discussion.chapterComment
import com.novelrealm.mobile.core.data.discussion.chapterCommentPage
import com.novelrealm.mobile.core.data.discussion.signedInGifFavorites
import com.novelrealm.mobile.core.data.live.chapterLiveRepository
import com.novelrealm.mobile.core.data.notification.FakeNotificationApi
import com.novelrealm.mobile.core.data.notification.notificationRepository
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionAction
import com.novelrealm.mobile.core.ui.comment.discussion.withDeleted
import com.novelrealm.mobile.core.ui.comment.thread.ThreadReaction
import com.novelrealm.mobile.core.ui.comment.thread.toThreadComment
import com.novelrealm.mobile.testing.MainDispatcherRule
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private const val CHAPTER_ID = 7L
private val OFFLINE_MESSAGE = UiText.Resource(R.string.error_network_unreachable_message)

private val Reply = chapterComment(id = 21, body = "Réponse").copy(userId = 30, pseudo = "Carole", mine = true)
private val MyRoot = chapterComment(id = 1, body = "Le mien").copy(userId = 10, pseudo = "Moi", mine = true)
private val AnsweredRoot =
    chapterComment(id = 2, body = "Racine").copy(userId = 20, pseudo = "Bob", mine = true, replies = listOf(Reply))
private val LaterRoot = chapterComment(id = 3, body = "Plus tard").copy(userId = 40, pseudo = "Dan")

class ChapterCommentsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val notificationApi = FakeNotificationApi()

    @Test
    fun onlyAReportedVisibleMessageAcknowledgesItsNotifications() = runTest {
        val seen = mutableListOf<Pair<SourceKind, Long>>()
        notificationApi.onMarkCommentRead = { kind, id ->
            seen += kind to id
            NotificationReadResponse(1, 0)
        }

        val viewModel = viewModel()
        assertEquals(0, seen.size)
        viewModel.dispatch(DiscussionAction.Seen(Reply.id))

        assertEquals(listOf(SourceKind.CHAPTER_COMMENT to Reply.id), seen)
    }

    private var pages: List<List<ChapterCommentResponse>> = emptyList()
    private var count = 0L
    private var failure: Exception? = null
    private val requestedPages = mutableListOf<Int>()

    /** The comments of one chapter, held in memory, read, deleted and reacted to as the server does. */
    private val commentApi = FakeChapterCommentApi().apply {
        onList = { _, page ->
            answer {
                requestedPages += page
                chapterCommentPage(pages.getOrElse(page) { emptyList() }, page = page, totalPages = pages.size)
            }
        }

        onCount = { CommentCountResponse(count) }
        onDelete = { answer {} }
    }

    private val feedbackApi = FakeChapterCommentFeedbackApi().apply {
        onReact = { commentId, body ->
            answer {
                val tallies = listOf(EmojiTallyResponse(count = 1, emoji = body.emoji))
                CommentReactionsResponse(commentId = commentId, myReactions = listOf(body.emoji), reactions = tallies)
            }
        }

        onVote = { commentId, body ->
            answer { CommentVotesResponse(commentId = commentId, dislikes = 1, likes = 0, myVote = body.value) }
        }
    }

    @Test
    fun theFirstPageTheTotalOfMessagesAndTheGifOfferLoadAtOnce() = runTest {
        pages = listOf(listOf(MyRoot, AnsweredRoot), listOf(LaterRoot))
        count = 4

        viewModel(gifAvailable = true).uiState.test {
            val state = awaitItem()

            assertFalse(state.isLoading)
            assertEquals(listOf(MyRoot, AnsweredRoot).map { it.toThreadComment() }, state.threads)
            assertEquals(4L, state.total)
            assertFalse(state.endReached)
            assertTrue(state.gifAvailable)
        }
    }

    @Test
    fun theTotalComesWithTheFirstPageAndTheCountIsNeverAskedApart() = runTest {
        val asked = mutableListOf<String>()

        commentApi.onList = { _, index ->
            asked += "page"
            chapterCommentPage(listOf(MyRoot), page = index, totalPages = 1, total = 3)
        }

        commentApi.onCount = {
            asked += "count"
            CommentCountResponse(count)
        }

        val viewModel = viewModel()

        assertEquals(3L, viewModel.uiState.value.total)
        assertEquals(listOf("page"), asked)
    }

    @Test
    fun aFirstPageWithoutTotalAsksForItOnceThePageArrived() = runTest {
        val asked = mutableListOf<String>()
        val page = CompletableDeferred<Unit>()

        count = 1
        commentApi.onList = { _, index ->
            asked += "page"
            page.await()
            chapterCommentPage(listOf(MyRoot), page = index, totalPages = 1)
        }

        commentApi.onCount = {
            asked += "count"
            CommentCountResponse(count)
        }

        val viewModel = viewModel()

        assertEquals(listOf("page"), asked)
        assertEquals(0L, viewModel.uiState.value.total)

        page.complete(Unit)

        assertEquals(1L, viewModel.uiState.value.total)
        assertEquals(listOf("page", "count"), asked)
    }

    @Test
    fun aChapterNotKnownYetAsksNothing() = runTest {
        viewModel(chapterId = 0).uiState.test {
            assertFalse(awaitItem().isLoading)
            assertEquals(emptyList<Int>(), requestedPages)
        }
    }

    @Test
    fun aFailedLoadShowsWhyAndARetryLoadsAgain() = runTest {
        failure = IOException("offline")

        val viewModel = viewModel()

        viewModel.uiState.test {
            assertEquals(OFFLINE_MESSAGE, awaitItem().error)

            failure = null
            pages = listOf(listOf(MyRoot))
            viewModel.dispatch(DiscussionAction.Retry)

            val reloaded = expectMostRecentItem()
            assertNull(reloaded.error)
            assertEquals(listOf(MyRoot).map { it.toThreadComment() }, reloaded.threads)
        }
    }

    @Test
    fun seeingMoreAddsTheNextPageOnceAndStopsAtTheEnd() = runTest {
        pages = listOf(listOf(MyRoot, AnsweredRoot), listOf(AnsweredRoot, LaterRoot))

        val viewModel = viewModel()

        viewModel.uiState.test {
            viewModel.dispatch(DiscussionAction.LoadMore)

            val state = expectMostRecentItem()
            assertEquals(listOf(MyRoot, AnsweredRoot, LaterRoot).map { it.toThreadComment() }, state.threads)
            assertTrue(state.endReached)

            viewModel.dispatch(DiscussionAction.LoadMore)
            assertEquals(listOf(0, 1), requestedPages)
        }
    }

    @Test
    fun revealingAReplySeesMoreUntilItsThreadIsLoadedThenHighlightsIt() = runTest {
        pages = listOf(listOf(MyRoot), listOf(AnsweredRoot), listOf(LaterRoot))

        val viewModel = viewModel()
        viewModel.dispatch(DiscussionAction.Reveal(Reply.id))
        viewModel.dispatch(DiscussionAction.Reveal(Reply.id))

        assertEquals(Reply.id, viewModel.uiState.value.highlightedCommentId)
        assertEquals(listOf(0, 1), requestedPages)
    }

    @Test
    fun aLinkToACommentTheMemberCannotReadSaysSoOnceEveryPageWasSearched() = runTest {
        pages = listOf(listOf(MyRoot), listOf(LaterRoot))

        val viewModel = viewModel()
        assertFalse(viewModel.uiState.value.commentMissing)

        viewModel.dispatch(DiscussionAction.Reveal(AnsweredRoot.id))

        assertTrue(viewModel.uiState.value.commentMissing)
        assertNull(viewModel.uiState.value.highlightedCommentId)
        assertEquals(listOf(0, 1), requestedPages)
    }

    @Test
    fun aSearchCutShortByAFailureDoesNotSayTheCommentIsMissing() = runTest {
        failure = IOException("offline")

        val viewModel = viewModel()
        viewModel.dispatch(DiscussionAction.Reveal(AnsweredRoot.id))

        assertFalse(viewModel.uiState.value.commentMissing)
        assertEquals(OFFLINE_MESSAGE, viewModel.uiState.value.error)
    }

    @Test
    fun aLinkToARemovedRootDoesNotHighlightItOrSearchTheRemainingPages() = runTest {
        val marker = listOf(AnsweredRoot.copy(deleted = true))
        pages = listOf(marker, listOf(LaterRoot))

        val model = viewModel()

        model.dispatch(DiscussionAction.Reveal(AnsweredRoot.id))

        assertNull(model.uiState.value.highlightedCommentId)
        assertFalse(model.uiState.value.commentMissing)
        assertEquals(listOf(0), requestedPages)
    }

    @Test
    fun deletingAnAnsweredRootKeepsTheReplyAndUndoRestoresTheRoot() = runTest {
        pages = listOf(listOf(AnsweredRoot))
        count = 2

        val viewModel = viewModel()

        viewModel.uiState.test {
            viewModel.dispatch(DiscussionAction.Delete(AnsweredRoot.id))
            assertEquals(listOf(AnsweredRoot.id), viewModel.uiState.value.removals.map { it.key })

            val preview = viewModel.uiState.value.withPendingRemovals()
            assertTrue(preview.threads.single().deleted)
            assertEquals(listOf(Reply).map { it.toThreadComment() }, preview.threads.single().replies)
            assertEquals(1L, preview.total)

            viewModel.finishRemoval(undo = true)
            assertEquals(listOf(AnsweredRoot).map { it.toThreadComment() }, viewModel.uiState.value.threads)
            assertEquals(2L, viewModel.uiState.value.total)
            viewModel.dispatch(DiscussionAction.Delete(AnsweredRoot.id))
            viewModel.finishRemoval(undo = false)

            val state = expectMostRecentItem()
            assertEquals(preview.threads, state.threads)
            assertEquals(1L, state.total)
            assertEquals(state, state.withDeleted(AnsweredRoot.id))
        }
    }

    @Test
    fun aFailedReplyRemovalRestoresTheReplyAndCanBeRetried() = runTest {
        pages = listOf(listOf(AnsweredRoot))
        count = 2

        val viewModel = viewModel()
        val delete = DiscussionAction.Delete(Reply.id)
        failure = IOException("offline")
        viewModel.dispatch(delete)
        viewModel.finishRemoval(undo = false)

        val failed = viewModel.uiState.value
        assertTrue(failed.removals.isEmpty())
        assertEquals(listOf(AnsweredRoot).map { it.toThreadComment() }, failed.threads)
        assertEquals(OFFLINE_MESSAGE, failed.actionError)
        assertEquals(2L, failed.total)

        failure = null
        viewModel.dispatch(delete)
        viewModel.finishRemoval(undo = false)

        val removed = viewModel.uiState.value
        assertEquals(listOf(AnsweredRoot.copy(replies = emptyList())).map { it.toThreadComment() }, removed.threads)
        assertEquals(1L, removed.total)
    }

    @Test
    fun reactionsAndVotesShowWhatTheServerReturns() = runTest {
        pages = listOf(listOf(AnsweredRoot))

        val viewModel = viewModel()

        viewModel.uiState.test {
            viewModel.dispatch(DiscussionAction.React(commentId = 21, emoji = "🔥"))
            viewModel.dispatch(DiscussionAction.Vote(commentId = 2, value = -1, active = true))

            val root = expectMostRecentItem().threads.single()
            assertEquals(listOf(ThreadReaction("🔥", 1, true)), root.replies.single().reactions)
            assertEquals(listOf("🔥"), root.replies.single().myReactions)
            assertEquals(1L, root.dislikeCount)
            assertEquals(-1, root.myVote)
        }
    }

    @Test
    fun aFailedActionLeavesTheThreadsAndShowsWhy() = runTest {
        pages = listOf(listOf(AnsweredRoot))

        val viewModel = viewModel()

        viewModel.uiState.test {
            failure = IOException("offline")
            viewModel.dispatch(DiscussionAction.React(commentId = 2, emoji = "🔥"))

            val state = expectMostRecentItem()
            assertEquals(OFFLINE_MESSAGE, state.actionError)
            assertEquals(listOf(AnsweredRoot).map { it.toThreadComment() }, state.threads)
        }
    }

    @Test
    fun aSecondTapWaitsForTheVoteOnItsWay() = runTest {
        val refused = CompletableDeferred<Unit>()
        val sent = mutableListOf<Pair<Long, Int>>()
        pages = listOf(listOf(AnsweredRoot))
        feedbackApi.onVote = { id, body ->
            sent += id to body.value
            refused.await()

            throw IOException("offline")
        }

        val viewModel = viewModel()
        repeat(2) { viewModel.dispatch(DiscussionAction.Vote(commentId = 2, value = 1, active = true)) }
        assertEquals(1, viewModel.uiState.value.threads.single().myVote)
        assertEquals(listOf(2L to 1), sent)

        refused.complete(Unit)

        assertEquals(listOf(2L to 1, 2L to 1), sent)
        assertEquals(listOf(AnsweredRoot).map { it.toThreadComment() }, viewModel.uiState.value.threads)
        assertEquals(OFFLINE_MESSAGE, viewModel.uiState.value.actionError)
    }

    @Test
    fun aVoteThatGoesThroughKeepsTheFailureOfAnotherAction() = runTest {
        val accepted = CompletableDeferred<Unit>()
        pages = listOf(listOf(AnsweredRoot))
        feedbackApi.onVote = { id, body ->
            accepted.await()
            CommentVotesResponse(id, 0, 1, body.value)
        }

        val viewModel = viewModel()
        viewModel.dispatch(DiscussionAction.Vote(commentId = 2, value = 1, active = true))
        failure = IOException("offline")
        viewModel.dispatch(DiscussionAction.React(commentId = 2, emoji = "🔥"))
        accepted.complete(Unit)

        assertEquals(1L, viewModel.uiState.value.threads.single().likeCount)
        assertEquals(OFFLINE_MESSAGE, viewModel.uiState.value.actionError)
    }

    @Test
    fun aFailedActionOnTheListIsNotTheComposersAndTheNextActionClearsIt() = runTest {
        pages = listOf(listOf(AnsweredRoot))

        val viewModel = viewModel()
        failure = IOException("offline")
        viewModel.dispatch(DiscussionAction.Vote(commentId = 2, value = 1, active = true))

        viewModel.dispatch(DiscussionAction.StartNewThread)
        assertEquals(OFFLINE_MESSAGE, viewModel.uiState.value.actionError)
        assertNull(viewModel.uiState.value.sendError)

        failure = null
        viewModel.dispatch(DiscussionAction.React(commentId = 2, emoji = "🔥"))
        assertNull(viewModel.uiState.value.actionError)
    }

    private fun viewModel(chapterId: Long = CHAPTER_ID, gifAvailable: Boolean = false): ChapterCommentsViewModel {
        val composer = DiscussionComposerStore(
            userRepository(),
            GifRepository(
                FakeGifApi().apply { onAvailability = { GifAvailabilityResponse(gifAvailable) } },
            ),
            CoroutineScope(mainDispatcherRule.dispatcher),
            signedInGifFavorites(),
        )

        val updates = DiscussionUpdatesRepository(chapterLiveRepository(), notificationRepository(notificationApi))

        return ChapterCommentsViewModel(chapterId, CommentRepository(commentApi, feedbackApi), updates, composer)
    }

    private fun <T> answer(result: () -> T): T {
        failure?.let { throw it }

        return result()
    }
}

/** Ends the notice of the only removal waiting, with « Annuler » when [undo]. */
private fun ChapterCommentsViewModel.finishRemoval(undo: Boolean) =
    dispatch(DiscussionAction.FinishRemoval(uiState.value.removals.single().notice.id, undo))
