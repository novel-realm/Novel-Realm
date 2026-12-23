package com.novelrealm.mobile.core.data.download.manager

import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.chapter.ChapterListChange
import com.novelrealm.mobile.core.data.chapter.ChapterListRepository
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.chapter.ChapterUpdate
import com.novelrealm.mobile.core.data.chaptercache.CachedChapter
import com.novelrealm.mobile.core.data.chaptercache.DownloadedTexts
import com.novelrealm.mobile.core.data.chapterlookup.GetChapter
import com.novelrealm.mobile.core.data.chapterlookup.GetChaptersByNovelId
import com.novelrealm.mobile.core.data.download.DownloadTestbed
import com.novelrealm.mobile.core.data.download.TEST_SITE_KEY
import com.novelrealm.mobile.core.data.download.TEST_SOURCE_ID
import com.novelrealm.mobile.core.data.history.GetNextChapters
import com.novelrealm.mobile.core.data.history.HistoryRepository
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.novellookup.GetNovel
import com.novelrealm.mobile.core.database.networkChapter
import com.novelrealm.mobile.core.database.novel
import com.novelrealm.mobile.core.preference.library.LibraryPreferences
import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val COUNT = 6

@OptIn(ExperimentalCoroutinesApi::class)
class ReaderDownloadsTest {

    private class Reading(val bed: DownloadTestbed, val reader: ReaderDownloads, val novel: Novel,
        val chapters: List<Chapter>)

    /** A novel of six chapters listed as a site lists them, the newest first, in the reader's order here. */
    private suspend fun TestScope.reading(): Reading {
        val bed = DownloadTestbed.open(backgroundScope, UnconfinedTestDispatcher(testScheduler))
        val novel = bed.db.novel(sourceId = TEST_SOURCE_ID)
        val added = ChapterListRepository(bed.db.handler).updateFromRemote(ChapterListChange(added = (1..COUNT).map {
            networkChapter(novel.id, it).copy(sourceOrder = (COUNT - it).toLong())
        }))

        val chapterRepository = ChapterRepository(bed.db.handler)
        val next = GetNextChapters(GetChaptersByNovelId(chapterRepository), GetNovel(NovelRepository(bed.db.handler)),
            HistoryRepository(bed.db.handler), GetChapter(chapterRepository))
        val reader = ReaderDownloads(bed.manager, bed.deleteDownload, next,
            LibraryPreferences(InMemoryPreferenceStore()))

        return Reading(bed, reader, novel, added.sortedBy { it.chapterNumber })
    }

    @Test
    fun readingADownloadedChapterDownloadsAheadAsManyAsAsked() = runTest {
        val reading = reading()
        val (first, second) = reading.chapters

        reading.bed.preferences.autoDownloadWhileReading.set(3)
        reading.bed.writeOnDisk(reading.novel, first)
        reading.bed.writeOnDisk(reading.novel, second)
        reading.reader.downloadAhead(reading.novel, first, second)
        advanceTimeBy(1.minutes)
        runCurrent()

        assertEquals(reading.chapters.take(4).map { it.id }.toSet(),
            reading.bed.manager.getDownloadedChapterIds(reading.chapters, reading.novel))
    }

    @Test
    fun theReaderFindsADownloadWhereTheDownloaderWroteIt() = runTest {
        val reading = reading()
        val chapter = reading.chapters.first()

        reading.bed.manager.downloadChapters(reading.novel, listOf(chapter))
        advanceTimeBy(1.minutes)
        runCurrent()

        assertEquals("Text of ${chapter.url}", DownloadedTexts(reading.bed.root)
            .read(CachedChapter(TEST_SITE_KEY, chapter.url), reading.novel.url))
    }

    @Test
    fun aChapterReadFromTheSiteDownloadsNothingAhead() = runTest {
        val reading = reading()
        val (first, second) = reading.chapters

        reading.bed.preferences.autoDownloadWhileReading.set(3)
        reading.bed.writeOnDisk(reading.novel, second)
        reading.reader.downloadAhead(reading.novel, first, second)

        assertTrue(reading.bed.manager.queueState.value.isEmpty())
    }

    @Test
    fun aChapterOpenedLeavesTheQueueThenComesBackBeforeTheOthers() = runTest {
        val reading = reading()
        val (first, second, third) = reading.chapters

        reading.bed.source.answer = { awaitCancellation() }
        reading.bed.manager.downloadChapters(reading.novel, listOf(first, second, third))

        assertNotNull(reading.reader.cancelQueued(second.id))
        assertEquals(listOf(first.id, third.id), reading.bed.manager.queueState.value.map { it.chapter.id })

        reading.reader.queueFirst(second.id)

        assertEquals(listOf(second.id, first.id, third.id),
            reading.bed.manager.queueState.value.map { it.chapter.id })
    }

    @Test
    fun theChapterAsManyPlacesBackAsTheSettingsSayIsDeletedWhenTheReaderCloses() = runTest {
        val reading = reading()
        val chapters = reading.chapters.mapIndexed { index, chapter -> chapter.copy(read = index < 2) }

        chapters.forEach { reading.bed.writeOnDisk(reading.novel, it) }
        reading.bed.preferences.removeAfterReadSlots.set(1)
        reading.reader.deleteAfterRead(reading.novel, chapters, chapters[2])

        assertEquals(COUNT, reading.bed.manager.getDownloadCount())

        reading.reader.deletePending()

        // The chapter one place before the one finished goes; the first, two places before, stays
        assertEquals((chapters - chapters[1]).map { it.id }.toSet(),
            reading.bed.manager.getDownloadedChapterIds(chapters, reading.novel))
    }

    @Test
    fun aBookmarkSetWhileReadingKeepsTheDownloadWhetherItComesBeforeOrAfterTheEnd() = runTest {
        val reading = reading()
        val (before, after, plain) = reading.chapters

        reading.chapters.forEach { reading.bed.writeOnDisk(reading.novel, it) }
        reading.bed.preferences.removeAfterReadSlots.set(0)

        // The reader's list was read as it opened: none of its rows holds a bookmark.
        reading.bookmark(before, true)
        reading.reader.deleteAfterRead(reading.novel, reading.chapters, before)
        reading.reader.deleteAfterRead(reading.novel, reading.chapters, after)
        reading.bookmark(after, true)
        reading.reader.deleteAfterRead(reading.novel, reading.chapters, plain)
        reading.reader.deletePending()

        assertEquals((reading.chapters - plain).map { it.id }.toSet(),
            reading.bed.manager.getDownloadedChapterIds(reading.chapters, reading.novel))
    }

    @Test
    fun aBookmarkTakenOffWhileReadingNoLongerKeepsTheDownload() = runTest {
        val reading = reading()

        reading.bookmark(reading.chapters.first(), true)

        val listed = ChapterRepository(reading.bed.db.handler).getChaptersByNovelId(reading.novel.id)
            .sortedBy { it.chapterNumber }

        reading.bed.writeOnDisk(reading.novel, listed.first())
        reading.bed.preferences.removeAfterReadSlots.set(0)
        reading.bookmark(listed.first(), false)
        reading.reader.deleteAfterRead(reading.novel, listed, listed.first())
        reading.reader.deletePending()

        assertEquals(0, reading.bed.manager.getDownloadCount())
    }

    private suspend fun Reading.bookmark(chapter: Chapter, bookmarked: Boolean) =
        ChapterRepository(bed.db.handler).update(ChapterUpdate(chapter.id) { bookmark = bookmarked })
}
