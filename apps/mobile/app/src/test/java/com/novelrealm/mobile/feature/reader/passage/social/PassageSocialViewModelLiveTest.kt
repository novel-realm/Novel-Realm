package com.novelrealm.mobile.feature.reader.passage.social

import com.novelrealm.client.model.ChapterActivityResponse
import com.novelrealm.client.model.PassageCommentResponse
import com.novelrealm.client.model.SourceKind
import com.novelrealm.mobile.core.data.account.FakeProfileApi
import com.novelrealm.mobile.core.data.account.Restriction
import com.novelrealm.mobile.core.data.account.RestrictionChange
import com.novelrealm.mobile.core.data.account.userRepository
import com.novelrealm.mobile.core.data.anchor.AnchorRepository
import com.novelrealm.mobile.core.data.anchor.FakeAnnotationAnchorApi
import com.novelrealm.mobile.core.data.comments.discussion.LIVE_QUIET_PERIOD
import com.novelrealm.mobile.core.data.discussion.DiscussionComposerStore
import com.novelrealm.mobile.core.data.discussion.DiscussionUpdatesRepository
import com.novelrealm.mobile.core.data.discussion.FakeGifApi
import com.novelrealm.mobile.core.data.discussion.GifRepository
import com.novelrealm.mobile.core.data.discussion.signedInGifFavorites
import com.novelrealm.mobile.core.data.live.FakeChapterLiveApi
import com.novelrealm.mobile.core.data.live.LiveSignal
import com.novelrealm.mobile.core.data.live.chapterLiveRepository
import com.novelrealm.mobile.core.data.live.discussionEvent
import com.novelrealm.mobile.core.data.live.openedConnection
import com.novelrealm.mobile.core.data.notification.notificationRepository
import com.novelrealm.mobile.core.data.passage.FakePassageActivityApi
import com.novelrealm.mobile.core.data.passage.FakePassageCommentApi
import com.novelrealm.mobile.core.data.passage.PassageRepository
import com.novelrealm.mobile.core.data.passage.blockActivity
import com.novelrealm.mobile.core.data.passage.chapterActivity
import com.novelrealm.mobile.core.data.passage.passageComment
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionAction
import com.novelrealm.mobile.core.ui.comment.thread.toThreadComment
import com.novelrealm.mobile.testing.MainDispatcherRule
import java.io.IOException
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

private const val CHAPTER_ID = 7L
private const val OPEN_BLOCK = 3
private const val OTHER_BLOCK = 8

/** The marks of the passages, and the open thread, follow what other readers do while the chapter is shown. */
@OptIn(ExperimentalCoroutinesApi::class)
class PassageSocialViewModelLiveTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private var activity = chapterActivity()
    private var thread: List<PassageCommentResponse> = emptyList()
    private var activityRequests = 0
    private val threadRequests = mutableListOf<Int>()

    private val passageActivityApi = FakePassageActivityApi().apply {
        onActivity = {
            activityRequests++
            activity
        }
    }

    private val passageCommentApi = FakePassageCommentApi().apply {
        onThread = { blockIndex ->
            threadRequests += blockIndex
            thread
        }
    }

    private val server = MutableSharedFlow<LiveSignal>()
    private val restrictions = MutableSharedFlow<RestrictionChange>()
    private val liveApi = FakeChapterLiveApi().apply { onConnect = { openedConnection(server) } }

    @Test
    fun aChangeOfTheOpenThreadRefetchesTheMarksAndTheThread() = runTest {
        val viewModel = shownViewModel()
        val newComment = passageComment(id = 5, body = "Bien vu")
        activity = chapterActivity(blocks = listOf(blockActivity(OPEN_BLOCK, commentCount = 1)))
        thread = listOf(newComment)

        receive(discussionEvent(SourceKind.PASSAGE_COMMENT, blockIndex = OPEN_BLOCK))

        assertEquals(2, activityRequests)
        assertEquals(listOf(OPEN_BLOCK, OPEN_BLOCK), threadRequests)
        assertEquals(listOf(newComment).map { it.toThreadComment() }, viewModel.uiState.value.discussion.threads)
        assertEquals(setOf(newComment.id), viewModel.uiState.value.discussion.arrivals)
        viewModel.dispatch(DiscussionAction.ShowArrivals)
        assertEquals(emptySet<Long>(), viewModel.uiState.value.discussion.arrivals)
        assertEquals(1L, viewModel.uiState.value.activity.getValue(OPEN_BLOCK).commentCount)
    }

    @Test
    fun editingWhileTheChapterOpensKeepsTheOtherParagraphsMarks() = runTest {
        val marks = CompletableDeferred<ChapterActivityResponse>()
        val mine = passageComment(id = 5, body = "First").copy(mine = true)
        thread = listOf(mine)
        passageActivityApi.onActivity = { marks.await() }
        passageCommentApi.onUpdate = { _, request -> mine.copy(body = request.body, edited = true) }

        val model = shownViewModel()

        model.dispatch(DiscussionAction.StartEdit(mine.toThreadComment(), mine.id))
        model.dispatch(DiscussionAction.ChangeDraft("Corrected"))
        model.dispatch(DiscussionAction.Send)

        val other = blockActivity(OTHER_BLOCK, commentCount = 2)
        marks.complete(chapterActivity(blocks = listOf(blockActivity(OPEN_BLOCK, commentCount = 1), other)))

        val state = model.uiState.value
        assertEquals("Corrected", state.discussion.threads.single().body)
        assertEquals(other, state.activity[OTHER_BLOCK])
        assertEquals(1L, state.threadCommentCount)
    }

    @Test
    fun aLateReadCannotBringBackTheMarkOfADeletedComment() = runTest {
        val initial = CompletableDeferred<ChapterActivityResponse>()
        val mine = passageComment(id = 5, body = "First").copy(mine = true)
        val other = blockActivity(OTHER_BLOCK, commentCount = 2)
        thread = listOf(mine)
        passageActivityApi.onActivity = {
            if (thread.isNotEmpty()) initial.await() else chapterActivity(blocks = listOf(other))
        }

        passageCommentApi.onDelete = { thread = emptyList() }

        val model = shownViewModel()

        model.dispatch(DiscussionAction.Delete(mine.id))

        val notice = model.uiState.value.discussion.removals.single().notice
        model.dispatch(DiscussionAction.FinishRemoval(notice.id, undo = false))
        initial.complete(chapterActivity(blocks = listOf(blockActivity(OPEN_BLOCK, commentCount = 1), other)))

        val state = model.uiState.value
        assertEquals(0L, state.discussion.total)
        assertEquals(0L, state.threadCommentCount)
        assertEquals(other, state.activity[OTHER_BLOCK])
    }

    @Test
    fun aChangeOfAnotherBlockRefetchesTheMarksOnly() = runTest {
        shownViewModel()

        receive(discussionEvent(SourceKind.PASSAGE_COMMENT, blockIndex = OTHER_BLOCK))

        assertEquals(2, activityRequests)
        assertEquals(listOf(OPEN_BLOCK), threadRequests)
    }

    @Test
    fun aChangeWhileTheThreadOpensHandsItsFirstAnswerToTheNextRequest() = runTest {
        passageCommentApi.onThread = {
            if (threadRequests.isEmpty()) awaitFirstAnswer() else throw IOException("tunnel")
        }

        val viewModel = shownViewModel()

        receive(discussionEvent(SourceKind.PASSAGE_COMMENT))

        assertEquals(false, viewModel.uiState.value.discussion.isLoading)
        assertEquals(true, viewModel.uiState.value.discussion.error != null)
    }

    @Test
    fun aChangeOfTheChapterCommentsLeavesThePassagesAlone() = runTest {
        shownViewModel()

        receive(discussionEvent(SourceKind.CHAPTER_COMMENT))

        assertEquals(1, activityRequests)
        assertEquals(listOf(OPEN_BLOCK), threadRequests)
    }

    @Test
    fun aBlockOverTheOpenThreadReadsTheMarksAndTheThreadAgain() = runTest {
        val kept = passageComment(id = 5, body = "Bien vu")
        activity = chapterActivity(blocks = listOf(blockActivity(OPEN_BLOCK, commentCount = 2)))
        thread = listOf(kept, passageComment(id = 6, body = "Hidden"))

        val viewModel = shownViewModel()
        activity = chapterActivity(blocks = listOf(blockActivity(OPEN_BLOCK, commentCount = 1)))
        thread = listOf(kept)
        restrictions.emit(RestrictionChange(1L, Restriction.Block, active = true))
        advanceTimeBy(LIVE_QUIET_PERIOD + 1.milliseconds)

        assertEquals(listOf(kept).map { it.toThreadComment() }, viewModel.uiState.value.discussion.threads)
        assertEquals(1L, viewModel.uiState.value.activity.getValue(OPEN_BLOCK).commentCount)
    }

    @Test
    fun aStreamOpenedAgainAfterAnOutageRefetchesTheOpenThread() = runTest {
        var attempt = 0
        liveApi.onConnect = {
            attempt++

            if (attempt > 1) {
                openedConnection(server)
            } else {
                flow {
                    emit(LiveSignal.Opened)

                    throw IOException("tunnel")
                }
            }
        }

        shownViewModel()
        advanceTimeBy(LIVE_QUIET_PERIOD * 4)

        assertEquals(2, liveApi.connections)
        assertEquals(2, activityRequests)
        assertEquals(listOf(OPEN_BLOCK, OPEN_BLOCK), threadRequests)
    }

    private suspend fun awaitFirstAnswer(): Nothing {
        threadRequests += OPEN_BLOCK
        awaitCancellation()
    }

    private suspend fun TestScope.receive(signal: LiveSignal) {
        server.emit(signal)
        advanceTimeBy(LIVE_QUIET_PERIOD + 1.milliseconds)
    }

    /** The chapter on screen, with the thread of [OPEN_BLOCK] open. */
    private fun TestScope.shownViewModel(): PassageSocialViewModel {
        val composer = DiscussionComposerStore(
            userRepository(FakeProfileApi().apply { onMe = { throw IOException("offline") } }),
            GifRepository(FakeGifApi()),
            CoroutineScope(mainDispatcherRule.dispatcher),
            signedInGifFavorites(),
        )

        val updates = DiscussionUpdatesRepository(chapterLiveRepository(liveApi, backgroundScope),
            notificationRepository(), restrictions)

        val viewModel = PassageSocialViewModel(CHAPTER_ID, PassageRepository(passageActivityApi, passageCommentApi),
            updates, composer, AnchorRepository(FakeAnnotationAnchorApi()))

        viewModel.onAction(PassageSocialAction.OpenThread(OPEN_BLOCK))
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()

        return viewModel
    }
}
