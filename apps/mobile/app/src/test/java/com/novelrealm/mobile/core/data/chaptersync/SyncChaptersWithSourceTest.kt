package com.novelrealm.mobile.core.data.chaptersync

import com.novelrealm.mobile.core.data.chapter.ChapterUpdate
import com.novelrealm.mobile.core.data.chapterlookup.getChapterSort
import com.novelrealm.mobile.core.data.source.PagedSource
import com.novelrealm.mobile.core.data.source.novel.SChapter
import com.novelrealm.mobile.core.data.source.siteChapters
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.database.chapters
import com.novelrealm.mobile.core.database.novel
import java.io.IOException
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A site list of chapters 1 to 12 without chapter 4, the newest first. */
private val WITHOUT_FOUR = siteChapters(1..12).without(4)

/** This list of a site less its chapters [numbers]. */
private fun List<SChapter>.without(vararg numbers: Int) = filterNot { it.chapterNumber.toInt() in numbers }

class SyncChaptersWithSourceTest {

    @Test
    fun eachPageAddsItsOwnChaptersAndNothingLeavesBeforeTheListEnds() = runTest {
        val harness = ChapterSyncHarness(DatabaseFixture.open())
        val novel = harness.listedBefore(harness.fixture.novel())
        val source = PagedSource(WITHOUT_FOUR.chunked(4)).apply { pageMillis = 1 }
        val seen = mutableListOf<Int>()

        harness.fixture.chapters(novel.id, 4)
        source.beforePage = {
            val rows = harness.rows(novel.id)

            seen += rows.size
            assertNull(rows.getValue("/chapter/4").state_removed_at)
        }

        harness.list(novel, source)

        assertEquals(listOf(4, 8, 12), seen)
        assertNull(harness.rows(novel.id)["/chapter/4"])
        assertEquals(11, harness.rows(novel.id).size)
    }

    @Test
    fun aChapterTheSiteDropsKeepsTheMembersMarksAndLeavesTheList() = runTest {
        val harness = ChapterSyncHarness(DatabaseFixture.open())
        val novel = harness.listedBefore(harness.fixture.novel())
        val dropped = harness.fixture.chapters(novel.id, 4).last()

        harness.chapters.setRead(listOf(dropped.id), read = true)
        harness.list(novel, PagedSource(WITHOUT_FOUR.chunked(4)))

        val row = harness.rows(novel.id).getValue("/chapter/4")

        assertEquals(FLOW_START, row.state_removed_at)
        assertTrue(row.user_read)
    }

    @Test
    fun aDownloadedChapterTheSiteDropsStaysRemovedSoItsTextStillOpens() = runTest {
        val harness = ChapterSyncHarness(DatabaseFixture.open())
        val novel = harness.listedBefore(harness.fixture.novel())

        harness.fixture.chapters(novel.id, 4)
        harness.downloadedUrls += "/chapter/4"
        harness.list(novel, PagedSource(WITHOUT_FOUR.chunked(4)))

        assertEquals(FLOW_START, harness.rows(novel.id).getValue("/chapter/4").state_removed_at)
    }

    @Test
    fun aRemovedChapterKeepsItsPlaceAsTheSiteAddsAndDropsOthers() = runTest {
        val harness = ChapterSyncHarness(DatabaseFixture.open())
        val novel = harness.fixture.novel()

        harness.downloadedUrls += listOf("/chapter/4", "/chapter/5", "/chapter/1")
        harness.list(novel, PagedSource(siteChapters(1..12).chunked(4)))
        harness.list(novel, PagedSource(siteChapters(1..13).without(4).chunked(4)))
        harness.list(novel, PagedSource(siteChapters(1..15).without(4, 5, 1).chunked(4)))

        val order = getChapterSort(novel, sortDescending = false)

        assertEquals((1..15).map { "/chapter/$it" },
            harness.chapterList.getAllChaptersByNovelId(novel.id).sortedWith(order).map { it.url })
    }

    @Test
    fun aListThatChangesNothingLeavesTheRemovedChaptersWhereTheyAre() = runTest {
        val harness = ChapterSyncHarness(DatabaseFixture.open())
        val novel = harness.fixture.novel()

        harness.downloadedUrls += "/chapter/4"
        harness.list(novel, PagedSource(siteChapters(1..12).chunked(4)))
        harness.list(novel, PagedSource(WITHOUT_FOUR.chunked(4)))

        val before = harness.rows(novel.id)

        harness.list(novel, PagedSource(WITHOUT_FOUR.chunked(4)))

        assertEquals(before, harness.rows(novel.id))
    }

    @Test
    fun aChapterTheSitePublishesAgainIsNoLongerRemoved() = runTest {
        val harness = ChapterSyncHarness(DatabaseFixture.open())
        val novel = harness.fixture.novel()

        harness.downloadedUrls += "/chapter/4"
        harness.list(novel, PagedSource(siteChapters(1..12).chunked(4)))
        harness.list(novel, PagedSource(WITHOUT_FOUR.chunked(4)))

        val announced = harness.list(novel, PagedSource(siteChapters(1..12).chunked(4)))
        val listed = harness.chapters.getChaptersByNovelId(novel.id)
            .sortedWith(getChapterSort(novel, sortDescending = false))

        assertEquals((1..12).map { "/chapter/$it" }, listed.map { it.url })
        assertEquals(emptyList<Long>(), announced.map { it.id })
    }

    @Test
    fun theChapterBeingReadStaysRemovedWhenTheListItsReaderAskedForDropsIt() = runTest {
        val harness = ChapterSyncHarness(DatabaseFixture.open())
        val novel = harness.fixture.novel()
        val read = harness.fixture.chapters(novel.id, 4).last()

        harness.sync.await(ChapterSyncInput(novel, PagedSource(WITHOUT_FOUR.chunked(4)), reading = read.id))

        assertEquals(FLOW_START, harness.rows(novel.id).getValue("/chapter/4").state_removed_at)
        assertEquals(12, harness.rows(novel.id).size)
    }

    @Test
    fun theWholeListGivesTheOrderAndTheFetchDatesFromOneStart() = runTest {
        val harness = ChapterSyncHarness(DatabaseFixture.open())
        val novel = harness.listedBefore(harness.fixture.novel())

        harness.fixture.chapters(novel.id, 3)
        harness.list(novel, PagedSource(WITHOUT_FOUR.chunked(4)))

        val rows = harness.rows(novel.id)

        WITHOUT_FOUR.forEachIndexed { index, chapter ->
            val row = rows.getValue(chapter.url)

            assertEquals(index.toLong(), row.remote_order)
            assertFalse(row.state_provisional)
        }

        val added = WITHOUT_FOUR.withIndex().filter { (_, chapter) -> chapter.chapterNumber > 3 }

        added.forEach { (index, chapter) ->
            assertEquals(FLOW_START - index.milliseconds, rows.getValue(chapter.url).state_date_fetch)
        }

        assertEquals(FLOW_START, harness.novels.getNovelById(novel.id).chapterListCompleteAt)
    }

    @Test
    fun aRenamedChapterCarriesItsMarksWithTheirStampsAndIsSynced() = runTest {
        val harness = ChapterSyncHarness(DatabaseFixture.open())
        val novel = harness.listedBefore(harness.fixture.novel())
        val old = harness.fixture.chapters(novel.id, 4).last()

        harness.chapters.update(ChapterUpdate(old.id) {
            read = true
            bookmark = true
        })

        val oldRow = harness.rows(novel.id).getValue("/chapter/4")
        val renamed = siteChapters(1..4).map { if (it.url == "/chapter/4") it.copy(url = "/chapter/4-renamed") else it }

        val announced = harness.list(novel, PagedSource(listOf(renamed)))
        val row = harness.rows(novel.id).getValue("/chapter/4-renamed")

        assertTrue(row.user_read && row.user_bookmark && row.sync_dirty)
        assertEquals(oldRow.user_read_modified_at, row.user_read_modified_at)
        assertEquals(oldRow.user_bookmark_modified_at, row.user_bookmark_modified_at)
        assertEquals(oldRow.state_date_fetch, row.state_date_fetch)
        assertTrue(announced.none { it.url == "/chapter/4-renamed" })
    }

    @Test
    fun pagesThatComeFasterThanTheIntervalAreWrittenTogether() = runTest {
        val harness = ChapterSyncHarness(DatabaseFixture.open(), pageInterval = 300.milliseconds)
        val novel = harness.listedBefore(harness.fixture.novel())
        val pages = siteChapters(1..600).chunked(10)
        val source = PagedSource(pages).apply { pageMillis = 10 }
        val before = harness.fixture.driver.queriesOf("remote_url IN")

        harness.list(novel, source)

        val writes = harness.fixture.driver.queriesOf("remote_url IN") - before

        assertTrue("$writes writes for 60 pages", writes in 2..pages.size / 10)
        assertEquals((0 until 600).map { it.toLong() }, harness.rows(novel.id).values.map { it.remote_order }.sorted())
        assertEquals(600, harness.rows(novel.id).size)
    }

    @Test
    fun aListThatFailsKeepsWhatArrivedAndRemovesNothing() = runTest {
        val harness = ChapterSyncHarness(DatabaseFixture.open())
        val novel = harness.listedBefore(harness.fixture.novel())
        val source = PagedSource(WITHOUT_FOUR.chunked(4)).apply {
            pageMillis = 1
            failAt = 2
        }

        harness.fixture.chapters(novel.id, 4)

        val failure = runCatching { harness.list(novel, source) }.exceptionOrNull()

        assertTrue("$failure", failure is IOException)

        val rows = harness.rows(novel.id)

        assertEquals(12, rows.size)
        assertNull(rows["/chapter/3"]?.state_removed_at)
        assertNull(rows.getValue("/chapter/4").state_removed_at)
        assertEquals(novel.chapterListCompleteAt, harness.novels.getNovelById(novel.id).chapterListCompleteAt)
    }

    @Test
    fun aListOfANovelListedBeforeAnnouncesItsNewChapters() = runTest {
        val harness = ChapterSyncHarness(DatabaseFixture.open())
        val novel = harness.listedBefore(harness.fixture.novel())

        harness.fixture.chapters(novel.id, 3)

        val announced = harness.list(novel, PagedSource(listOf(siteChapters(1..5))))

        assertEquals(setOf("/chapter/4", "/chapter/5"), announced.map { it.url }.toSet())
        assertNotNull(harness.novels.getNovelById(novel.id).lastUpdate)
    }
}
