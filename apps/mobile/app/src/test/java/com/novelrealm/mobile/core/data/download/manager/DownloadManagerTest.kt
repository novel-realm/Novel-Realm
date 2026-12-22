package com.novelrealm.mobile.core.data.download.manager

import com.novelrealm.mobile.core.data.category.CategoryRepository
import com.novelrealm.mobile.core.data.category.NewCategory
import com.novelrealm.mobile.core.data.category.NovelCategoryRepository
import com.novelrealm.mobile.core.data.chapter.ChapterUpdate
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.download.DownloadTestbed
import com.novelrealm.mobile.core.data.download.queue.Download
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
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
    fun aBookmarkedChapterIsKeptUnlessTheSettingsSayOtherwise() = runTest {
        val bed = bed()
        val (novel, chapters) = bed.novelWithChapters(2)

        ChapterRepository(bed.db.handler).update(ChapterUpdate(chapters[0].id) { bookmark = true })

        val stored = ChapterRepository(bed.db.handler).getChaptersByNovelId(novel.id)

        chapters.forEach { bed.writeOnDisk(novel, it) }
        bed.manager.deleteChapters(stored, novel)

        assertTrue(bed.manager.isChapterDownloaded(chapters[0].url, novel))
        assertFalse(bed.manager.isChapterDownloaded(chapters[1].url, novel))

        bed.preferences.removeBookmarkedChapters.set(true)
        bed.manager.deleteChapters(stored, novel)

        assertFalse(bed.manager.isChapterDownloaded(chapters[0].url, novel))
    }

    @Test
    fun aNovelOfAShelfExcludedFromTheRemovalKeepsItsDownloads() = runTest {
        val bed = bed()
        val (novel, chapters) = bed.novelWithChapters(1)
        val categories = CategoryRepository(bed.db.handler)

        categories.insert(NewCategory("Summer", 0))

        val summer = categories.getAll().single { it.name == "Summer" }

        NovelCategoryRepository(bed.db.handler).setNovelCategories(novel.id, listOf(summer.id))
        bed.preferences.removeExcludeCategories.set(setOf(summer.downloadSettingKey))
        bed.writeOnDisk(novel, chapters[0])
        bed.manager.enqueueChaptersToDelete(listOf(chapters[0].copy(read = true)), novel)
        bed.manager.deletePendingChapters()

        assertTrue(bed.manager.isChapterDownloaded(chapters[0].url, novel))
    }

    @Test
    fun theChaptersLeftToDeleteAreDeletedWhenTheReaderAsks() = runTest {
        val bed = bed()
        val (novel, chapters) = bed.novelWithChapters(3)

        chapters.forEach { bed.writeOnDisk(novel, it) }
        bed.manager.enqueueChaptersToDelete(chapters.take(2), novel)

        assertEquals(3, bed.manager.getDownloadCount())

        bed.manager.deletePendingChapters()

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
}
