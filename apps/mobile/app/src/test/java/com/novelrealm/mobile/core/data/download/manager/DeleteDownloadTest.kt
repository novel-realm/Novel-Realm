package com.novelrealm.mobile.core.data.download.manager

import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.chapter.ChapterListChange
import com.novelrealm.mobile.core.data.chapter.ChapterListRepository
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.chapter.ChapterUpdate
import com.novelrealm.mobile.core.data.download.DownloadTestbed
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.database.SEED_TIME
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DeleteDownloadTest {

    private class Shelf(val bed: DownloadTestbed, val novel: Novel, val chapters: List<Chapter>) {
        val downloaded get() = bed.manager.getDownloadedChapterIds(chapters, novel)

        suspend fun markRead(chapters: List<Chapter>) =
            bed.deleteDownload.onMarkedRead(chapters.map { it.copy(read = true) })
    }

    /** A novel of three downloaded chapters, the downloads going once a chapter is marked read. */
    private suspend fun TestScope.shelf(): Shelf {
        val bed = DownloadTestbed.open(backgroundScope, UnconfinedTestDispatcher(testScheduler))
        val (novel, chapters) = bed.novelWithChapters(3)

        chapters.forEach { bed.writeOnDisk(novel, it) }
        bed.preferences.removeAfterMarkedAsRead.set(true)

        return Shelf(bed, novel, chapters)
    }

    @Test
    fun aBookmarkedChapterMarkedReadKeepsItsDownloadUnlessTheSettingsSayOtherwise() = runTest {
        val shelf = shelf()
        val marked = shelf.chapters.mapIndexed { index, chapter -> chapter.copy(bookmark = index == 0) }

        shelf.markRead(marked)

        assertEquals(setOf(marked[0].id), shelf.downloaded)

        shelf.bed.preferences.removeBookmarkedChapters.set(true)
        shelf.markRead(marked)

        assertEquals(emptySet<Long>(), shelf.downloaded)
    }

    @Test
    fun aChapterMarkedReadKeepsItsFileWhileAnotherAccountHasItToRead() = runTest {
        val shelf = shelf()
        val (first) = shelf.chapters

        shelf.bed.unreadByAnother += first.url
        shelf.markRead(shelf.chapters)

        assertEquals(setOf(first.id), shelf.downloaded)

        shelf.bed.unreadByAnother -= first.url
        shelf.markRead(shelf.chapters)

        assertEquals(emptySet<Long>(), shelf.downloaded)
    }

    @Test
    fun aQueuedChapterMarkedReadLeavesTheQueueEvenWhenAnotherAccountHasItToRead() = runTest {
        val shelf = shelf()
        val (first) = shelf.chapters

        shelf.bed.manager.deleteChapters(listOf(first), shelf.novel)
        shelf.bed.source.answer = { awaitCancellation() }
        shelf.bed.manager.downloadChapters(shelf.novel, listOf(first), autoStart = false)
        shelf.bed.unreadByAnother += first.url
        shelf.markRead(listOf(first))

        assertEquals(emptyList<Long>(), shelf.bed.manager.queueState.value.map { it.chapter.id })
    }

    @Test
    fun theReaderLeavesTheFilesAnotherAccountHasToReadAndADeletionByHandDoesNot() = runTest {
        val shelf = shelf()
        val (first, second) = shelf.chapters

        shelf.bed.unreadByAnother += first.url
        shelf.bed.deleteDownload.enqueue(listOf(first, second), shelf.novel)
        shelf.bed.deleteDownload.deletePending()

        assertEquals(setOf(first.id, shelf.chapters[2].id), shelf.downloaded)

        shelf.bed.manager.deleteChapters(shelf.chapters, shelf.novel)

        assertEquals(emptySet<Long>(), shelf.downloaded)
    }

    @Test
    fun aBookmarkSetBeforeTheReaderClosesKeepsAChapterItsSiteRemoved() = runTest {
        val shelf = shelf()
        val (first) = shelf.chapters
        val handler = shelf.bed.db.handler

        ChapterListRepository(handler)
            .updateFromRemote(ChapterListChange(removedIds = listOf(first.id), removedAt = SEED_TIME))
        shelf.bed.deleteDownload.enqueue(listOf(first), shelf.novel)
        ChapterRepository(handler).update(ChapterUpdate(first.id) { bookmark = true })
        shelf.bed.deleteDownload.deletePending()

        assertEquals(shelf.chapters.map { it.id }.toSet(), shelf.downloaded)
    }
}
