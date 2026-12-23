package com.novelrealm.mobile.core.data.chaptersync

import com.novelrealm.mobile.core.data.chapterlookup.getChapterSort
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.source.PagedSource
import com.novelrealm.mobile.core.data.source.novel.SChapter
import com.novelrealm.mobile.core.data.source.siteChapters
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.database.novel
import java.io.IOException
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val PAGE = 4

/** A novel whose site changes its list, each list an hour after the one before, every chapter being downloaded. */
private class ChangingSite(val harness: ChapterSyncHarness, val novel: Novel) {

    /** The site lists [chapters], page by page, and fails before the page [failAt]; [meanwhile] runs before each. */
    suspend fun lists(chapters: List<SChapter>, failAt: Int? = null, meanwhile: suspend () -> Unit = {}) {
        harness.downloadedUrls += chapters.map { it.url }
        harness.list(novel, PagedSource(chapters.chunked(PAGE)).apply {
            this.failAt = failAt
            beforePage = { meanwhile() }
        })

        harness.startsAt += 1.hours
    }

    /** The server tells of the chapters [numbers], which the phone lacks, and every one of them is downloaded. */
    suspend fun serverLists(numbers: IntRange) {
        harness.startsAt += 1.seconds
        harness.downloadedUrls += addresses(numbers)
        harness.insertServerChapters.await(novel.id, numbers.map {
            ServerChapter("/chapter/$it", "Chapter $it", it.toDouble(), 1_000L + it, it.toLong(), harness.startsAt)
        })
    }

    /** The addresses of every chapter kept, the removed ones included, in the order of reading. */
    suspend fun order(): List<String> = harness.chapterList.getAllChaptersByNovelId(novel.id)
        .sortedWith(getChapterSort(novel, sortDescending = false))
        .map { it.url }

    companion object {
        suspend fun open(): ChangingSite {
            val harness = ChapterSyncHarness(DatabaseFixture.open())

            return ChangingSite(harness, harness.fixture.novel())
        }
    }
}

private fun List<SChapter>.without(vararg numbers: Int) = filterNot { it.chapterNumber.toInt() in numbers }

private fun addresses(numbers: IntRange) = numbers.map { "/chapter/$it" }

class ChapterListDiffTest {

    @Test
    fun aRemovedChapterKeepsItsPlaceAfterAListTheNetworkCutShort() = runTest {
        val site = ChangingSite.open()

        site.lists(siteChapters(1..12))
        site.lists(siteChapters(1..12).without(4))

        val failure = runCatching { site.lists(siteChapters(1..14).without(4), failAt = 1) }.exceptionOrNull()

        site.lists(siteChapters(1..14).without(4))

        assertTrue("$failure", failure is IOException)
        assertEquals(addresses(1..14), site.order())
    }

    @Test
    fun aRemovedChapterStaysAfterTheOneBeforeItOnceTheSitePublishesThatOneAgain() = runTest {
        val site = ChangingSite.open()

        site.lists(siteChapters(1..12))
        site.lists(siteChapters(1..12).without(4, 5))
        site.lists(siteChapters(1..12).without(5))

        assertEquals(addresses(1..12), site.order())
    }

    @Test
    fun theChaptersOfFormerAddressesStandWithThoseOfTheirNumbers() = runTest {
        val site = ChangingSite.open()
        val moved = siteChapters(1..6).without(3).map { it.copy(url = "/moved/${it.chapterNumber.toInt()}") }

        site.lists(siteChapters(1..6))
        site.lists(moved)

        val order = listOf("/moved/1", "/chapter/1", "/moved/2", "/chapter/2", "/chapter/3", "/moved/4", "/chapter/4",
            "/moved/5", "/chapter/5", "/moved/6", "/chapter/6")

        assertEquals(order, site.order())

        site.lists(moved)

        assertEquals(order, site.order())
    }

    @Test
    fun theChaptersTheServerAddsDuringAListMoveNoRemovedOne() = runTest {
        val site = ChangingSite.open()
        val left = siteChapters(1..11).without(4, 10)

        site.lists(siteChapters(1..5))
        site.lists(left, meanwhile = { site.serverLists(6..10) })

        val first = site.order()

        site.lists(left)

        assertEquals(List(2) { addresses(1..11) }, listOf(first, site.order()))
    }

    @Test
    fun aChapterOnlyTheServerStillListsStandsByItsNumber() = runTest {
        val site = ChangingSite.open()

        site.serverLists(1..6)
        site.lists(siteChapters(1..6).without(4))

        assertEquals(addresses(1..6), site.order())
    }

    @Test
    fun theLastChapterRemovedStaysBeforeTheChaptersOfANewVolume() = runTest {
        val site = ChangingSite.open()
        val volume = siteChapters(1..2).map { it.copy(url = "/second${it.url}") }

        site.lists(siteChapters(1..5))
        site.lists(siteChapters(1..5).without(5))
        site.lists(volume + siteChapters(1..5).without(5))

        assertEquals(addresses(1..5) + volume.map { it.url }.reversed(), site.order())
    }
}
