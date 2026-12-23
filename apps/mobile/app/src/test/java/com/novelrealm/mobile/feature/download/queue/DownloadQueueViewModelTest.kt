package com.novelrealm.mobile.feature.download.queue

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.chapter.ChapterListChange
import com.novelrealm.mobile.core.data.chapter.ChapterListRepository
import com.novelrealm.mobile.core.data.download.DownloadTestbed
import com.novelrealm.mobile.core.data.download.queue.Download
import com.novelrealm.mobile.core.data.download.queue.DownloadWarning
import com.novelrealm.mobile.core.data.download.work.DownloadQueueRepository
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DownloadQueueViewModelTest {

    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private var warning: DownloadWarning? = null

    private class Screen(val bed: DownloadTestbed, val viewModel: DownloadQueueViewModel) {
        val rows get() = viewModel.uiState.value.rows
    }

    // A site that never answers, so that the queue stays as the test leaves it.
    private suspend fun TestScope.screen(): Screen {
        val bed = DownloadTestbed.open(backgroundScope, UnconfinedTestDispatcher(testScheduler))
        val viewModel = DownloadQueueViewModel(DownloadQueueRepository(bed.manager, { warning }, bed.preferences))

        bed.source.answer = { awaitCancellation() }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        return Screen(bed, viewModel)
    }

    @Test
    fun theRowsFollowTheQueueAndTheStateOfEachChapter() = runTest {
        val screen = screen()
        val (novel, chapters) = screen.bed.novelWithChapters(3)

        screen.bed.manager.downloadChapters(novel, chapters, autoStart = false)
        runCurrent()

        assertEquals(chapters.map { it.id }, screen.rows.map { it.chapterId })
        assertTrue(screen.rows.all { it.state == Download.State.QUEUE })

        screen.bed.manager.queueState.value.first().status = Download.State.DOWNLOADING
        runCurrent()

        assertEquals(Download.State.DOWNLOADING, screen.rows.first().state)
    }

    @Test
    fun aChapterWithoutATitleIsNamedByItsNumberInTheQueue() = runTest {
        val screen = screen()
        val (novel, chapters) = screen.bed.novelWithChapters(1)

        screen.bed.manager.downloadChapters(novel, chapters.map { it.copy(name = "") }, autoStart = false)
        runCurrent()

        assertEquals(UiText.Resource(R.string.common_chapter_number, listOf("1")), screen.rows.single().chapterTitle)
    }

    @Test
    fun aRowTellsWhenItsSiteLetsTheQueueAskAgain() = runTest {
        val screen = screen()
        val (novel, chapters) = screen.bed.novelWithChapters(1)

        screen.bed.manager.downloadChapters(novel, chapters, autoStart = false)
        screen.bed.manager.queueState.value.single().waitsUntil = 90_000L
        runCurrent()

        assertEquals(90_000L, screen.rows.single().waitsUntil)
    }

    @Test
    fun aChapterMovesToTheBottomAndTheQueueSortsByNumber() = runTest {
        val screen = screen()
        val (novel, chapters) = screen.bed.novelWithChapters(3)

        screen.bed.manager.downloadChapters(novel, chapters, autoStart = false)
        screen.viewModel.onAction(DownloadQueueAction.Move(chapters[0].id, toTop = false))
        runCurrent()

        assertEquals(listOf(chapters[1].id, chapters[2].id, chapters[0].id), screen.rows.map { it.chapterId })

        screen.viewModel.onAction(DownloadQueueAction.Sort(QueueSort.NUMBER_DESCENDING))
        runCurrent()

        assertEquals(chapters.reversed().map { it.id }, screen.rows.map { it.chapterId })
        assertEquals(screen.rows.map { it.chapterId }, screen.bed.store.restore().map { it.chapterId })
    }

    @Test
    fun cancellingASeriesEmptiesItsRowsAndKeepsTheOthers() = runTest {
        val screen = screen()
        val (river, riverChapters) = screen.bed.novelWithChapters(2, "A River")
        val (forest, forestChapters) = screen.bed.novelWithChapters(2, "A Forest")

        screen.bed.manager.downloadChapters(river, riverChapters, autoStart = false)
        screen.bed.manager.downloadChapters(forest, forestChapters, autoStart = false)
        screen.viewModel.onAction(DownloadQueueAction.CancelSeries(river.id))
        runCurrent()

        assertEquals(forestChapters.map { it.id }, screen.rows.map { it.chapterId })
    }

    @Test
    fun theScreenTellsWhyTheQueueWaits() = runTest {
        warning = DownloadWarning.NO_WIFI

        val screen = screen()

        runCurrent()

        assertEquals(DownloadWarning.NO_WIFI, screen.viewModel.uiState.value.waiting)
    }

    @Test
    fun cancellingAllEmptiesTheQueue() = runTest {
        val screen = screen()
        val (novel, chapters) = screen.bed.novelWithChapters(3)

        screen.bed.manager.downloadChapters(novel, chapters, autoStart = false)
        screen.viewModel.onAction(DownloadQueueAction.CancelAll)
        runCurrent()

        assertTrue(screen.viewModel.uiState.value.isEmpty)
        assertTrue(screen.bed.store.restore().isEmpty())
    }

    @Test
    fun aQueuedChapterTheSiteNoLongerListsDoesNotStopTheQueueFromSorting() = runTest {
        val screen = screen()
        val (novel, chapters) = screen.bed.novelWithChapters(3)

        screen.bed.manager.downloadChapters(novel, chapters, autoStart = false)
        ChapterListRepository(screen.bed.db.handler)
            .updateFromRemote(ChapterListChange(droppedIds = listOf(chapters[1].id)))
        screen.viewModel.onAction(DownloadQueueAction.Sort(QueueSort.NUMBER_DESCENDING))
        runCurrent()

        assertEquals(listOf(chapters[2].id, chapters[0].id), screen.bed.store.restore().map { it.chapterId })
    }
}
