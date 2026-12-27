package com.novelrealm.mobile.feature.reader.comment.discussion

import com.novelrealm.client.model.ChapterCommentResponse
import com.novelrealm.client.model.CommentCountResponse
import com.novelrealm.client.model.SourceKind
import com.novelrealm.mobile.core.data.account.Restriction
import com.novelrealm.mobile.core.data.account.RestrictionChange
import com.novelrealm.mobile.core.data.account.userRepository
import com.novelrealm.mobile.core.data.comments.discussion.LIVE_QUIET_PERIOD
import com.novelrealm.mobile.core.data.comments.discussion.LIVE_STOP_DELAY_MILLIS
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
import com.novelrealm.mobile.core.data.live.FakeChapterLiveApi
import com.novelrealm.mobile.core.data.live.LiveSignal
import com.novelrealm.mobile.core.data.live.chapterLiveRepository
import com.novelrealm.mobile.core.data.live.discussionEvent
import com.novelrealm.mobile.core.data.live.openedConnection
import com.novelrealm.mobile.core.data.notification.notificationRepository
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionAction
import com.novelrealm.mobile.core.ui.comment.thread.toThreadComment
import com.novelrealm.mobile.testing.MainDispatcherRule
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

private const val CHAPTER_ID = 7L
private const val AUTHOR_ID = 2L

private val FirstRoot = chapterComment(id = 1, body = "Premier")
private val SecondRoot = chapterComment(id = 2, body = "Deuxième")
private val NewRoot = chapterComment(id = 3, body = "Nouveau")
private val NewestRoot = chapterComment(id = 4, body = "Le plus récent")

/** The discussion of the chapter follows the comments other readers post while it is shown. */
@OptIn(ExperimentalCoroutinesApi::class)
class ChapterCommentsViewModelLiveTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private var pages: List<List<ChapterCommentResponse>> = listOf(listOf(FirstRoot))
    private val requestedPages = mutableListOf<Int>()

    private val commentApi = FakeChapterCommentApi().apply {
        onList = { _, page ->
            requestedPages += page
            chapterCommentPage(pages.getOrElse(page) { emptyList() }, page = page, totalPages = pages.size)
        }

        onCount = { CommentCountResponse(pages.sumOf { page -> page.size }.toLong()) }
    }

    private val server = MutableSharedFlow<LiveSignal>()
    private val restrictions = MutableSharedFlow<RestrictionChange>()
    private val reported = MutableSharedFlow<Long>()
    private val liveApi = FakeChapterLiveApi().apply { onConnect = { openedConnection(server) } }

    @Test
    fun aBurstOfNewCommentsRefetchesTheDiscussionOnceItQuietsDown() = runTest {
        val viewModel = viewModel()
        show(viewModel)
        pages = listOf(listOf(NewRoot, FirstRoot))

        repeat(3) {
            server.emit(discussionEvent(SourceKind.CHAPTER_COMMENT))
            advanceTimeBy(LIVE_QUIET_PERIOD / 2)
        }

        assertEquals(listOf(0), requestedPages)

        advanceTimeBy(LIVE_QUIET_PERIOD)
        runCurrent()

        assertEquals(listOf(0, 0), requestedPages)
        assertEquals(listOf(NewRoot, FirstRoot).map { it.toThreadComment() }, viewModel.uiState.value.threads)
        assertEquals(2L, viewModel.uiState.value.total)
        assertEquals(setOf(NewRoot.id), viewModel.uiState.value.arrivals)
        viewModel.dispatch(DiscussionAction.ShowArrivals)
        assertEquals(emptySet<Long>(), viewModel.uiState.value.arrivals)
    }

    @Test
    fun theRefetchKeepsEveryPageTheReaderAlreadyUnfolded() = runTest {
        pages = listOf(listOf(FirstRoot), listOf(SecondRoot))

        val viewModel = viewModel()
        show(viewModel)
        viewModel.dispatch(DiscussionAction.LoadMore)
        pages = listOf(listOf(NewRoot), listOf(FirstRoot, SecondRoot))

        server.emit(discussionEvent(SourceKind.CHAPTER_COMMENT))
        advanceTimeBy(LIVE_QUIET_PERIOD + 1.milliseconds)

        assertEquals(listOf(0, 1, 0, 1), requestedPages)
        assertEquals(listOf(NewRoot, FirstRoot, SecondRoot).map { it.toThreadComment() },
            viewModel.uiState.value.threads)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun aNewRootLeavesTheLastVisibleThreadInPlaceAcrossThePageBoundary() = runTest {
        pages = listOf(listOf(SecondRoot, FirstRoot), emptyList())

        val model = viewModel()
        show(model)
        pages = listOf(listOf(NewRoot, SecondRoot), listOf(FirstRoot))
        server.emit(discussionEvent(SourceKind.CHAPTER_COMMENT))
        advanceTimeBy(LIVE_QUIET_PERIOD + 1.milliseconds)

        val state = model.uiState.value
        assertEquals(listOf(SecondRoot, FirstRoot).map { it.toThreadComment() },
            state.threads.filterNot { it.id in state.arrivals })
        model.dispatch(DiscussionAction.LoadMore)
        assertEquals(listOf(NewRoot, SecondRoot, FirstRoot).map { it.toThreadComment() }, model.uiState.value.threads)
    }

    @Test
    fun aChangeOfThePassagesLeavesTheDiscussionAlone() = runTest {
        show(viewModel())

        server.emit(discussionEvent(SourceKind.PASSAGE_COMMENT, blockIndex = 4))
        advanceTimeBy(LIVE_QUIET_PERIOD * 2)

        assertEquals(listOf(0), requestedPages)
    }

    @Test
    fun aMuteSetOrLiftedOverTheChapterReadsTheDiscussionAgain() = runTest {
        pages = listOf(listOf(SecondRoot, FirstRoot))

        val viewModel = viewModel()
        show(viewModel)

        for ((muted, readable) in listOf(true to listOf(FirstRoot), false to listOf(SecondRoot, FirstRoot))) {
            pages = listOf(readable)
            restrictions.emit(RestrictionChange(AUTHOR_ID, Restriction.Mute, active = muted))
            advanceTimeBy(LIVE_QUIET_PERIOD + 1.milliseconds)

            assertEquals(readable.map { it.toThreadComment() }, viewModel.uiState.value.threads)
            assertEquals(readable.size.toLong(), viewModel.uiState.value.total)
        }
    }

    @Test
    fun aReportedCommentTakesItsThreadAwayFromTheOpenDiscussion() = runTest {
        pages = listOf(listOf(SecondRoot, FirstRoot))

        val viewModel = viewModel()
        show(viewModel)
        pages = listOf(listOf(FirstRoot))
        reported.emit(SecondRoot.id)
        advanceTimeBy(LIVE_QUIET_PERIOD + 1.milliseconds)

        assertEquals(listOf(FirstRoot).map { it.toThreadComment() }, viewModel.uiState.value.threads)
        assertEquals(1L, viewModel.uiState.value.total)
    }

    @Test
    fun aBlockTakesAwayTheThreadANewRootHadPushedToTheNextPage() = runTest {
        pages = listOf(listOf(NewRoot, SecondRoot), listOf(FirstRoot))

        val viewModel = viewModel()
        show(viewModel)
        pages = listOf(listOf(NewestRoot, NewRoot), listOf(FirstRoot))
        restrictions.emit(RestrictionChange(AUTHOR_ID, Restriction.Block, active = true))
        advanceTimeBy(LIVE_QUIET_PERIOD + 1.milliseconds)

        assertEquals(listOf(NewestRoot, NewRoot).map { it.toThreadComment() }, viewModel.uiState.value.threads)
        assertFalse(viewModel.uiState.value.endReached)
    }

    @Test
    fun aMuteTakesAwayTheRepliesOfAThreadANewRootHadPushedToTheNextPage() = runTest {
        val answered = SecondRoot.copy(replies = listOf(chapterComment(id = 3, body = "Réponse")))
        pages = listOf(listOf(answered), listOf(FirstRoot))

        val viewModel = viewModel()
        show(viewModel)
        pages = listOf(listOf(NewestRoot), listOf(SecondRoot), listOf(FirstRoot))
        restrictions.emit(RestrictionChange(AUTHOR_ID, Restriction.Mute, active = true))
        advanceTimeBy(LIVE_QUIET_PERIOD + 1.milliseconds)

        assertEquals(listOf(NewestRoot, SecondRoot).map { it.toThreadComment() }, viewModel.uiState.value.threads)
    }

    @Test
    fun theOlderThreadABlockUncoversShowsAtOnce() = runTest {
        pages = listOf(listOf(NewRoot, SecondRoot), listOf(FirstRoot))

        val viewModel = viewModel()
        show(viewModel)
        pages = listOf(listOf(NewRoot, FirstRoot))
        restrictions.emit(RestrictionChange(AUTHOR_ID, Restriction.Block, active = true))
        advanceTimeBy(LIVE_QUIET_PERIOD + 1.milliseconds)

        assertEquals(listOf(NewRoot, FirstRoot).map { it.toThreadComment() }, viewModel.uiState.value.threads)
        assertEquals(emptySet<Long>(), viewModel.uiState.value.arrivals)
    }

    @Test
    fun theStreamIsOpenOnlyWhileTheDiscussionIsShownAndOutlivesARotation() = runTest {
        val viewModel = viewModel()
        runCurrent()
        assertEquals(0, liveApi.connections)

        show(viewModel).cancel()
        show(viewModel).cancel()
        advanceTimeBy(LIVE_STOP_DELAY_MILLIS - 1)
        assertEquals(1, liveApi.openConnections)

        advanceTimeBy(2)
        runCurrent()

        assertEquals(0, liveApi.openConnections)
        assertEquals(1, liveApi.connections)
    }

    @Test
    fun comingBackToTheChapterRefetchesWhatChangedInTheMeantime() = runTest {
        val viewModel = viewModel()
        show(viewModel).cancel()
        advanceTimeBy(LIVE_STOP_DELAY_MILLIS + 1)
        pages = listOf(listOf(NewRoot, FirstRoot))

        show(viewModel)

        assertEquals(listOf(NewRoot, FirstRoot).map { it.toThreadComment() }, viewModel.uiState.value.threads)
        assertEquals(2, liveApi.connections)
    }

    /** The panel on screen, collecting the state as `collectAsStateWithLifecycle` does while the reader is open. */
    private fun TestScope.show(viewModel: ChapterCommentsViewModel): Job =
        backgroundScope.launch { viewModel.uiState.collect {} }.also { runCurrent() }

    private fun TestScope.viewModel(): ChapterCommentsViewModel {
        val composer = DiscussionComposerStore(
            userRepository(),
            GifRepository(FakeGifApi()),
            CoroutineScope(mainDispatcherRule.dispatcher),
            signedInGifFavorites(),
        )

        val updates = DiscussionUpdatesRepository(chapterLiveRepository(liveApi, backgroundScope),
            notificationRepository(), restrictions, reported)

        return ChapterCommentsViewModel(CHAPTER_ID, CommentRepository(commentApi, FakeChapterCommentFeedbackApi()),
            updates, composer)
    }
}
