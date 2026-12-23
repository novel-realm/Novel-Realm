package com.novelrealm.mobile.core.data.history

import com.novelrealm.mobile.core.data.chapter.ChapterListChange
import com.novelrealm.mobile.core.data.chapter.ChapterListRepository
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.chapterlookup.GetChapter
import com.novelrealm.mobile.core.data.chapterlookup.GetChaptersByNovelId
import com.novelrealm.mobile.core.data.chaptersync.ChapterSyncHarness
import com.novelrealm.mobile.core.data.novellookup.GetNovel
import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.source.PagedSource
import com.novelrealm.mobile.core.data.source.novel.SChapter
import com.novelrealm.mobile.core.data.source.siteChapters
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.database.SEED_TIME
import com.novelrealm.mobile.core.database.networkChapter
import com.novelrealm.mobile.core.database.novel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

private const val COUNT = 5

class GetNextChaptersTest {

    /** A novel of five chapters listed as a site lists them, the newest first, with the first two read. */
    private suspend fun DatabaseFixture.readingNovel(): Pair<Long, List<Long>> {
        val novelId = novel().id
        val added = ChapterListRepository(handler).updateFromRemote(ChapterListChange(added = (1..COUNT).map {
            networkChapter(novelId, it).copy(sourceOrder = (COUNT - it).toLong())
        }))

        val ids = added.sortedBy { it.chapterNumber }.map { it.id }

        ChapterRepository(handler).setRead(ids.take(2), read = true)

        return novelId to ids
    }

    private fun getNextChapters(fixture: DatabaseFixture): GetNextChapters {
        val chapters = ChapterRepository(fixture.handler)

        return GetNextChapters(GetChaptersByNovelId(chapters), GetNovel(NovelRepository(fixture.handler)),
            HistoryRepository(fixture.handler), GetChapter(chapters))
    }

    @Test
    fun theNextChaptersStartFromTheLastOneRead() = runTest {
        val fixture = DatabaseFixture.open()
        val (_, ids) = fixture.readingNovel()

        HistoryRepository(fixture.handler).upsertHistory(HistoryUpdate(ids[2], SEED_TIME, 60))

        assertEquals(ids.drop(2), getNextChapters(fixture).await().map { it.id })
    }

    @Test
    fun aChapterReadThroughGivesWayToTheOneAfterIt() = runTest {
        val fixture = DatabaseFixture.open()
        val (novelId, ids) = fixture.readingNovel()

        val next = getNextChapters(fixture).await(novelId, fromChapterId = ids[1], onlyUnread = false)

        assertEquals(ids.drop(2), next.map { it.id })
    }

    @Test
    fun aChapterTheSiteStoppedListingResumesAtItselfUntilItIsReadThrough() = runTest {
        val fixture = DatabaseFixture.open()
        val (novelId, ids) = fixture.readingNovel()

        ChapterListRepository(fixture.handler).updateFromRemote(ChapterListChange(removedIds = listOf(ids[2]),
            removedAt = SEED_TIME))

        val started = getNextChapters(fixture).await(novelId, fromChapterId = ids[2], onlyUnread = false)

        ChapterRepository(fixture.handler).setRead(listOf(ids[2]), read = true)

        val finished = getNextChapters(fixture).await(novelId, fromChapterId = ids[2], onlyUnread = false)

        assertEquals(ids.drop(2), started.map { it.id })
        assertEquals(ids.drop(3), finished.map { it.id })
    }

    @Test
    fun aChapterTheSiteListsAtAnotherAddressResumesThere() = runTest {
        val harness = ChapterSyncHarness(DatabaseFixture.open())
        val (novelId, ids) = harness.fixture.readingNovel()
        val novel = harness.listedBefore(harness.novels.getNovelById(novelId))
        val moved = siteChapters(1..COUNT).map { if (it.url == "/chapter/3") it.copy(url = "/moved/3") else it }

        harness.downloadedUrls += "/chapter/3"
        harness.list(novel, PagedSource(listOf(moved)))

        val relisted = harness.rows(novelId).getValue("/moved/3").id
        val started = getNextChapters(harness.fixture).await(novelId, fromChapterId = ids[2], onlyUnread = false)

        harness.chapters.setRead(listOf(relisted), read = true)

        val finished = getNextChapters(harness.fixture).await(novelId, fromChapterId = ids[2], onlyUnread = false)

        assertEquals(listOf(relisted) + ids.drop(3), started.map { it.id })
        assertEquals(ids.drop(3), finished.map { it.id })
    }

    @Test
    fun aChapterOfAVolumeTheSiteWithdrewIsNotTakenForThatOfTheNextVolume() = runTest {
        val harness = ChapterSyncHarness(DatabaseFixture.open())
        val novel = harness.fixture.novel()
        val volumes = (6 downTo 1).map { SChapter("/chapter/$it", "Chapter ${(it - 1) % 3 + 1}",
            ((it - 1) % 3 + 1).toFloat(), dateUpload = SEED_TIME.toEpochMilliseconds() + it) }

        harness.list(novel, PagedSource(listOf(volumes)))

        val ids = harness.rows(novel.id).mapValues { it.value.id }
        val left = ids.getValue("/chapter/2")

        harness.downloadedUrls += "/chapter/2"
        harness.list(novel, PagedSource(listOf(volumes.take(3))))

        val started = getNextChapters(harness.fixture).await(novel.id, fromChapterId = left, onlyUnread = false)

        harness.chapters.setRead(listOf(left), read = true)

        val finished = getNextChapters(harness.fixture).await(novel.id, fromChapterId = left, onlyUnread = false)
        val nextVolume = (4..6).map { ids.getValue("/chapter/$it") }

        assertEquals(listOf(left) + nextVolume, started.map { it.id })
        assertEquals(nextVolume, finished.map { it.id })
    }

    @Test
    fun onlyTheUnreadChaptersAreNext() = runTest {
        val fixture = DatabaseFixture.open()
        val (novelId, ids) = fixture.readingNovel()

        assertEquals(ids.drop(2), getNextChapters(fixture).await(novelId).map { it.id })
    }
}
