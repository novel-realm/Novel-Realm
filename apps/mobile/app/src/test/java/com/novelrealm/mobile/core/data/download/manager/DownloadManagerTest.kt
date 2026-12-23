package com.novelrealm.mobile.core.data.download.manager

import com.novelrealm.mobile.core.data.category.CategoryRepository
import com.novelrealm.mobile.core.data.category.NewCategory
import com.novelrealm.mobile.core.data.category.NovelCategoryRepository
import com.novelrealm.mobile.core.data.chapter.ChapterUpdate
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.download.DownloadTestbed
import com.novelrealm.mobile.core.data.download.queue.Download
import com.novelrealm.mobile.core.data.download.queue.DownloadError
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DownloadManagerTest {

    private suspend fun TestScope.bed() = DownloadTestbed.open(backgroundScope, UnconfinedTestDispatcher(testScheduler))

    @Test
    fun theNotifierActionDownloadsAtMostFifteenChaptersOfANovel() = runTest {
        val bed = bed()
        val (novel, chapters) = bed.novelWithChapters(20)

        bed.manager.downloadChapters(novel.id, chapters.map { it.id })
        advanceTimeBy(2.minutes)
        runCurrent()

        assertEquals(15, bed.manager.getDownloadCount())
        assertEquals(chapters.take(15).map { it.id }.toSet(), bed.manager.getDownloadedChapterIds(chapters, novel))
    }

    @Test
    fun aDownloadedChapterIsNotQueuedAgain() = runTest {
        val bed = bed()
        val (novel, chapters) = bed.novelWithChapters(2)

        bed.writeOnDisk(novel, chapters[0])
        bed.source.answer = { awaitCancellation() }
        bed.manager.downloadChapters(novel, chapters)

        assertEquals(listOf(chapters[1].id), bed.manager.queueState.value.map { it.chapter.id })
    }

    @Test
    fun theReaderReadsTheTextOfADownloadedChapterAndNothingOfAnother() = runTest {
        val bed = bed()
        val (novel, chapters) = bed.novelWithChapters(2)

        bed.writeOnDisk(novel, chapters[0], "Once upon a time")

        assertEquals("Once upon a time", bed.manager.readChapterText(novel, chapters[0]))
        assertNull(bed.manager.readChapterText(novel, chapters[1]))
    }

    @Test
    fun deletingChaptersRemovesTheirFilesTheirFolderAndTheirQueuedDownloads() = runTest {
        val bed = bed()
        val (novel, chapters) = bed.novelWithChapters(2)

        bed.writeOnDisk(novel, chapters[0])
        bed.manager.getDownloadCount()
        bed.source.answer = { awaitCancellation() }
        bed.manager.downloadChapters(novel, chapters)
        bed.manager.deleteChapters(chapters, novel)

        assertFalse(bed.fileOf(novel, chapters[0]).parentFile.exists())
        assertFalse(bed.manager.isChapterDownloaded(chapters[0].url, novel))
        assertTrue(bed.manager.queueState.value.isEmpty())
    }

    @Test
    fun aDeletionByHandTakesTheBookmarksAndTheShelvesTheSettingsKeep() = runTest {
        val bed = bed()
        val (novel, chapters) = bed.novelWithChapters(2)
        val categories = CategoryRepository(bed.db.handler)

        categories.insert(NewCategory("Summer", 0))

        val summer = categories.getAll().single { it.name == "Summer" }

        NovelCategoryRepository(bed.db.handler).setNovelCategories(novel.id, listOf(summer.id))
        bed.preferences.removeExcludeCategories.set(setOf(summer.settingKey))
        ChapterRepository(bed.db.handler).updateAll(chapters.map {
            ChapterUpdate(it.id) {
                read = true
                bookmark = true
            }
        })

        chapters.forEach { bed.writeOnDisk(novel, it) }
        bed.manager.deleteChapters(ChapterRepository(bed.db.handler).getChaptersByNovelId(novel.id), novel)

        assertEquals(emptySet<Long>(), bed.manager.getDownloadedChapterIds(chapters, novel))
    }

    @Test
    fun aNovelOfAShelfExcludedFromTheRemovalKeepsItsDownloads() = runTest {
        val bed = bed()
        val (novel, chapters) = bed.novelWithChapters(1)
        val categories = CategoryRepository(bed.db.handler)

        categories.insert(NewCategory("Summer", 0))

        val summer = categories.getAll().single { it.name == "Summer" }

        NovelCategoryRepository(bed.db.handler).setNovelCategories(novel.id, listOf(summer.id))
        bed.preferences.removeExcludeCategories.set(setOf(summer.settingKey))
        bed.writeOnDisk(novel, chapters[0])
        bed.deleteDownload.enqueue(listOf(chapters[0].copy(read = true)), novel)
        bed.deleteDownload.deletePending()

        assertTrue(bed.manager.isChapterDownloaded(chapters[0].url, novel))
    }

    @Test
    fun theChaptersLeftToDeleteAreDeletedWhenTheReaderAsks() = runTest {
        val bed = bed()
        val (novel, chapters) = bed.novelWithChapters(3)

        chapters.forEach { bed.writeOnDisk(novel, it) }
        bed.deleteDownload.enqueue(chapters.take(2), novel)

        assertEquals(3, bed.manager.getDownloadCount())

        bed.deleteDownload.deletePending()

        assertEquals(setOf(chapters[2].id), bed.manager.getDownloadedChapterIds(chapters, novel))
    }

    @Test
    fun aChapterStartedNowGoesToTheHeadOfTheQueue() = runTest {
        val bed = bed()
        val (novel, chapters) = bed.novelWithChapters(3)

        bed.source.answer = { awaitCancellation() }
        bed.manager.downloadChapters(novel, chapters, autoStart = false)
        bed.manager.startDownloadNow(chapters[2].id)
        runCurrent()

        assertEquals(chapters[2].id, bed.manager.queueState.value.first().chapter.id)
        assertEquals(Download.State.DOWNLOADING, bed.manager.queueState.value.first().status)
    }

    @Test
    fun theDownloaderStopsAndForgetsTheQueueOnceItsLastChapterIsWritten() = runTest {
        // The run follows the queue at once and the stored queue is written later, as their threads go on the phone:
        // the run sees the last chapter leave the queue before that write is done.
        val run = CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler))
        val bed = DownloadTestbed.withStoreOn(run, UnconfinedTestDispatcher(testScheduler),
            StandardTestDispatcher(testScheduler))
        val (novel, chapters) = bed.novelWithChapters(1)

        bed.manager.downloadChapters(novel, chapters)
        advanceTimeBy(1.minutes)
        runCurrent()

        assertEquals(Triple(true, false, 1), Triple(bed.fileOf(novel, chapters[0]).isFile, bed.downloader.isRunning,
            bed.notifier.completed))
        assertEquals(emptyList<Long>(), bed.store.restore().map { it.chapterId })
    }

    @Test
    fun aChapterTakenOutByAScreenThatClosesMeanwhileLeavesTheOthersDownloading() = runTest {
        val run = CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler))
        val bed = DownloadTestbed.withStoreOn(run, UnconfinedTestDispatcher(testScheduler),
            StandardTestDispatcher(testScheduler))
        val (novel, chapters) = bed.novelWithChapters(3)

        bed.source.answer = { awaitCancellation() }
        bed.manager.downloadChapters(novel, chapters)
        runCurrent()

        val first = bed.manager.queueState.value.take(1)
        val screen = launch(start = CoroutineStart.UNDISPATCHED) { bed.manager.cancelQueuedDownloads(first) }

        screen.cancel()
        runCurrent()

        assertEquals(2, bed.manager.queueState.value.size)
        assertTrue(bed.downloader.isRunning)
    }

    @Test
    fun chaptersQueuedByAScreenThatClosesMeanwhileStillDownload() = runTest {
        val run = CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler))
        val bed = DownloadTestbed.withStoreOn(run, UnconfinedTestDispatcher(testScheduler),
            StandardTestDispatcher(testScheduler))
        val (novel, chapters) = bed.novelWithChapters(2)

        bed.source.answer = { awaitCancellation() }

        val screen = launch(start = CoroutineStart.UNDISPATCHED) { bed.manager.downloadChapters(novel, chapters) }

        screen.cancel()
        runCurrent()

        val ids = chapters.map { it.id }

        assertEquals(Triple(ids, ids, true), Triple(bed.manager.queueState.value.map { it.chapter.id },
            bed.store.restore().map { it.chapterId }, bed.downloader.isRunning))
    }

    @Test
    fun theQueueOfTheNextProfileDownloadsWhileASiteStillAnswersThePreviousOne() = runTest {
        val bed = bed()
        val (novel, chapters) = bed.novelWithChapters(1)

        bed.source.answer = { withContext(NonCancellable) { awaitCancellation() } }
        bed.manager.downloadChapters(novel, chapters)
        runCurrent()
        bed.downloader.close()
        bed.source.answer = { "Text" }
        bed.downloader.restore()
        bed.downloader.start()
        runCurrent()

        assertTrue(bed.fileOf(novel, chapters.single()).isFile)
    }

    @Test
    fun aSiteThatFailsAfterAPauseLeavesItsChapterInLineAndTellsNothing() = runTest {
        val bed = bed()
        val (novel, chapters) = bed.novelWithChapters(1)
        val answered = CompletableDeferred<Unit>()

        bed.source.answer = {
            withContext(NonCancellable) { answered.await() }
            error("The page is not a chapter")
        }

        bed.manager.downloadChapters(novel, chapters)
        runCurrent()
        bed.downloader.stop(pause = true)
        answered.complete(Unit)
        runCurrent()

        assertEquals(Download.State.QUEUE, bed.manager.queueState.value.single().status)
        assertEquals(emptyList<DownloadError>(), bed.notifier.errors)
    }

    @Test
    fun theChaptersOfANovelAreQueuedFromTheFirstToTheLastWhateverTheOrderAsked() = runTest {
        val bed = bed()
        val (novel, chapters) = bed.novelWithChapters(3)

        bed.manager.downloadChapters(novel, listOf(chapters[1], chapters[2], chapters[0]), autoStart = false)

        assertEquals(chapters.map { it.id }, bed.manager.queueState.value.map { it.chapter.id })
    }

    @Test
    fun orderingTheQueueKeepsTheStoredChaptersWhoseSourceIsMissing() = runTest {
        val bed = bed()
        val (novel, chapters) = bed.novelWithChapters(2)
        val (forest, waiting) = bed.novelWithChapters(1, "A Forest")

        bed.store.addAll(listOf(Download(bed.source, forest, waiting.single())))
        bed.manager.downloadChapters(novel, chapters, autoStart = false)
        bed.manager.reorderQueue(bed.manager.queueState.value.reversed())

        val stored = bed.store.restore().map { it.chapterId }

        assertEquals(chapters.reversed().map { it.id }, stored - waiting.single().id)
        assertTrue(waiting.single().id in stored)
    }
}
