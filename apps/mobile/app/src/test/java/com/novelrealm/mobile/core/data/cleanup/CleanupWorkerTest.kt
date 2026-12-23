package com.novelrealm.mobile.core.data.cleanup

import com.novelrealm.mobile.core.data.category.NovelCategoryRepository
import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.chapter.ChapterListChange
import com.novelrealm.mobile.core.data.chapter.ChapterListRepository
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.chapter.ChapterUpdate
import com.novelrealm.mobile.core.data.history.HistoryRepository
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.novel.NovelUpdate
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.database.chapters
import com.novelrealm.mobile.core.database.novel
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private val NOW = Instant.parse("2026-12-16T10:00:00Z")
private val OLD = NOW - 91.days

/** The clean-up of a database of the tests, the chapters of [downloaded] novels on the phone. */
private class CleanupBed(val fixture: DatabaseFixture) {
    val novels = NovelRepository(fixture.handler)
    val chapters = ChapterRepository(fixture.handler)
    val downloaded = mutableSetOf<Long>()
    val cleanup = CleanupRepository(fixture.handler, chapters, HistoryRepository(fixture.handler),
        NovelCategoryRepository(fixture.handler), ::downloadedOf)

    fun downloadedOf(novelId: Long, rows: List<Chapter>): Set<Long> =
        if (novelId in downloaded) rows.mapTo(HashSet()) { it.id } else emptySet()

    suspend fun opened(novel: Novel, at: Instant): Novel {
        novels.update(NovelUpdate(novel.id) { lastOpenedAt = at })

        return novel
    }

    fun sql(statement: String) {
        fixture.driver.execute(null, statement, 0)
    }
}

class CleanupWorkerTest {

    @Test
    fun aBrowsedNovelGoesThirtyDaysAfterItWasLastOpenedUnlessTheMemberKeptSomething() = runTest {
        val bed = CleanupBed(DatabaseFixture.open())
        val stale = bed.opened(bed.fixture.novel("Stale", favorite = false), NOW - 31.days)
        val recent = bed.opened(bed.fixture.novel("Recent", favorite = false), NOW - 10.days)
        val kept = bed.opened(bed.fixture.novel("Kept"), NOW - 31.days)
        val marked = bed.opened(bed.fixture.novel("Marked", favorite = false), NOW - 31.days)
        val downloaded = bed.opened(bed.fixture.novel("Downloaded", favorite = false), NOW - 31.days)

        bed.chapters.update(ChapterUpdate(bed.fixture.chapters(marked.id, 2).first().id) { read = true })
        bed.fixture.chapters(downloaded.id, 1)
        bed.downloaded += downloaded.id

        assertEquals(1L, bed.cleanup.run(NOW).novels)
        assertNull(bed.novels.getNovelOrNull(stale.id))
        listOf(recent, kept, marked, downloaded).forEach { assertNotNull(bed.novels.getNovelOrNull(it.id)) }
    }

    @Test
    fun aBrowsedNovelStaysWhileTheOnlyChapterDownloadedLeftItsSite() = runTest {
        val bed = CleanupBed(DatabaseFixture.open())
        val browsed = bed.opened(bed.fixture.novel("Downloaded", favorite = false), NOW - 31.days)
        val chapter = bed.fixture.chapters(browsed.id, 1).single()

        ChapterListRepository(bed.fixture.handler)
            .updateFromRemote(ChapterListChange(removedIds = listOf(chapter.id), removedAt = OLD))
        bed.downloaded += browsed.id
        bed.cleanup.run(NOW)

        assertNotNull(bed.novels.getNovelOrNull(browsed.id))
    }

    @Test
    fun aNovelNeverOpenedCountsFromTheFirstCleanUpThatSawIt() = runTest {
        val bed = CleanupBed(DatabaseFixture.open())
        val browsed = bed.fixture.novel("Browsed", favorite = false)

        bed.cleanup.run(NOW)

        assertEquals(NOW, bed.novels.getNovelById(browsed.id).lastOpenedAt)

        bed.cleanup.run(NOW + 31.days)

        assertNull(bed.novels.getNovelOrNull(browsed.id))
    }

    @Test
    fun removedReadingsAndCategoryTombstonesGoOnceOldAndPushed() = runTest {
        val bed = CleanupBed(DatabaseFixture.open())
        val novel = bed.fixture.novel("Kept")
        val (first, second, third) = bed.fixture.chapters(novel.id, 3).map { it.id }
        val old = OLD.toEpochMilliseconds()

        bed.sql("INSERT INTO history(novel_id, chapter_id, read_at, read_at_modified_at, sync_dirty) VALUES " +
            "(${novel.id}, $first, NULL, $old, 0), (${novel.id}, $second, NULL, $old, 1), " +
            "(${novel.id}, $third, NULL, ${NOW.toEpochMilliseconds()}, 0)")
        bed.sql("INSERT INTO category(id, uuid, name, `order`, flags) VALUES (5, 'a', 'A', 1, 0), " +
            "(6, 'b', 'B', 2, 0), (7, 'c', 'C', 3, 0)")
        bed.sql("INSERT INTO novel_category(novel_id, category_id, member, modified_at, sync_dirty) VALUES " +
            "(${novel.id}, 5, 0, $old, 0), (${novel.id}, 6, 0, $old, 1), (${novel.id}, 7, 1, $old, 0)")

        val report = bed.cleanup.run(NOW)

        assertEquals(1L to 1L, report.readings to report.tombstones)
        assertEquals(0L, report.novels)
    }

    @Test
    fun theCleanUpRunsAtMostOnceADay() = runTest {
        val bed = CleanupBed(DatabaseFixture.open())

        assertTrue(bed.cleanup.isDue(NOW))

        bed.cleanup.run(NOW)

        assertFalse(bed.cleanup.isDue(NOW + 23.hours))
        assertTrue(bed.cleanup.isDue(NOW + 1.days))
    }
}
