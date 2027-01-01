package com.novelrealm.mobile.core.data.libraryupdate.work

import com.novelrealm.mobile.core.data.libraryupdate.LibraryUpdateTestbed
import com.novelrealm.mobile.core.data.libraryupdate.chapterOf
import com.novelrealm.mobile.core.data.libraryupdate.entry
import com.novelrealm.mobile.core.data.libraryupdate.libraryNovel
import com.novelrealm.mobile.core.data.libraryupdate.run.ManualUpdate
import com.novelrealm.mobile.core.data.libraryupdate.run.ManualUpdateSummary
import com.novelrealm.mobile.core.data.serverlist.EditionCursor
import com.novelrealm.mobile.core.preference.library.LibraryPreferences
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryUpdateJobTest {
    private val clock = object : Clock {
        override fun now() = Instant.fromEpochMilliseconds(100L)
    }

    @Test
    fun aManualUpdateChecksUnreadNovelsUntilTheMemberAsksToSkipThem() = runTest {
        val bed = LibraryUpdateTestbed(listOf(entry(libraryNovel(1), read = 0)))

        bed.job(testScheduler.timeSource).run(UpdateRequest(periodic = false), clock)

        assertEquals(listOf(1L), bed.asked.map { it.novel.id })
        assertEquals(0, bed.manualUpdates.first().skipped)
    }

    @Test
    fun aShelfWithNothingToCheckStillTellsWhenItWasUpdated() = runTest {
        val skipped = entry(libraryNovel(1), read = 4).copy(categories = listOf(2L))
        val bed = LibraryUpdateTestbed(listOf(skipped, entry(libraryNovel(2), read = 4)))

        bed.preferences.lastUpdatedTimestamp.set(50L)
        bed.preferences.autoUpdateNovelRestrictions.set(setOf(LibraryPreferences.NOVEL_HAS_UNREAD))
        bed.job(testScheduler.timeSource).run(UpdateRequest(periodic = false, categoryId = 2L), clock)

        assertEquals(listOf(ManualUpdate(2L, 0, 1)), bed.manualUpdates)
        assertEquals(0, bed.asked.size)
        assertEquals(100L, bed.preferences.lastUpdatedTimestamp.get())
    }

    @Test
    fun aSiteWithNoNewChaptersStillCountsAsChecked() = runTest {
        val bed = LibraryUpdateTestbed(listOf(entry(libraryNovel(1))))

        bed.job(testScheduler.timeSource).run(UpdateRequest(periodic = false), clock)

        val start = ManualUpdate(null, 1, 0)

        assertEquals(listOf(start, start.copy(summary = ManualUpdateSummary(1, 0, 0))), bed.manualUpdates)
        assertEquals(100L, bed.preferences.lastUpdatedTimestamp.get())
    }

    @Test
    fun aFailedSiteIsAFailureOfAnUpdateThatRan() = runTest {
        val bed = LibraryUpdateTestbed(listOf(entry(libraryNovel(1))))

        bed.preferences.lastUpdatedTimestamp.set(50L)
        bed.failing = setOf(1L)
        bed.job(testScheduler.timeSource).run(UpdateRequest(periodic = false), clock)

        assertEquals(ManualUpdateSummary(0, 1, 0), bed.manualUpdates.last().summary)
        assertEquals(1, bed.reports.single().failures.size)
        assertEquals(100L, bed.preferences.lastUpdatedTimestamp.get())
    }

    @Test
    fun aPartialUpdateCountsSuccessesFailuresSkippedNovelsAndNewChapters() = runTest {
        val library = listOf(entry(libraryNovel(1)), entry(libraryNovel(2)), entry(libraryNovel(3), read = 4))
        val bed = LibraryUpdateTestbed(library)

        bed.preferences.autoUpdateNovelRestrictions.set(setOf(LibraryPreferences.NOVEL_HAS_UNREAD))
        bed.siteChapters = { listOf(chapterOf(it.id, 10), chapterOf(it.id, 11)) }
        bed.failing = setOf(2L)
        bed.job(testScheduler.timeSource).run(UpdateRequest(periodic = false), clock)

        val start = ManualUpdate(null, 2, 1)

        assertEquals(listOf(start, start.copy(summary = ManualUpdateSummary(1, 1, 2))), bed.manualUpdates)
    }

    @Test
    fun anEmptyUpdateOnlyAnnouncesItsEmptyScope() = runTest {
        val bed = LibraryUpdateTestbed(emptyList())

        bed.job(testScheduler.timeSource).run(UpdateRequest(periodic = false), clock)

        assertEquals(listOf(ManualUpdate(null, 0, 0)), bed.manualUpdates)
    }

    @Test
    fun aProfileChangeDuringTheCheckSuppressesTheSummary() = runTest {
        val bed = LibraryUpdateTestbed(listOf(entry(libraryNovel(1))))

        bed.siteChapters = {
            bed.current = false
            listOf(chapterOf(it.id, 1))
        }

        bed.job(testScheduler.timeSource).run(UpdateRequest(periodic = false), clock)

        assertEquals(listOf(ManualUpdate(null, 1, 0)), bed.manualUpdates)
        assertEquals(0, bed.reports.size)
    }

    @Test
    fun aProfileChangeDuringTheDownloadsLeavesTheCountOfTheNextAccountAlone() = runTest {
        val bed = LibraryUpdateTestbed(listOf(entry(libraryNovel(1))))

        bed.siteChapters = { listOf(chapterOf(it.id, 1)) }
        bed.onDownload = { bed.current = false }
        bed.job(testScheduler.timeSource).run(UpdateRequest(periodic = false), clock)

        assertEquals(1, bed.reports.size)
        assertEquals(0, bed.preferences.newUpdatesCount.get())
    }

    @Test
    fun scheduledUpdatesStaySilentAndTellWhenTheyRan() = runTest {
        val bed = LibraryUpdateTestbed(listOf(entry(libraryNovel(1), read = 4)))

        bed.cursors = listOf(EditionCursor(1, 10))

        bed.preferences.lastUpdatedTimestamp.set(50L)
        bed.preferences.autoUpdateNovelRestrictions.set(setOf(LibraryPreferences.NOVEL_HAS_UNREAD))
        bed.job(testScheduler.timeSource).run(UpdateRequest(periodic = true), clock)

        assertEquals(100L, bed.preferences.lastUpdatedTimestamp.get())
        assertEquals(emptyList<ManualUpdate>(), bed.manualUpdates)
        assertEquals(emptyList<Long>(), bed.requestedEditions)
    }

    @Test
    fun anUpdateIsUnattendedEvenWhenTheMemberStartsIt() = runTest {
        val bed = LibraryUpdateTestbed(listOf(entry(libraryNovel(1))))

        listOf(true, false).forEach { bed.job(testScheduler.timeSource).run(UpdateRequest(periodic = it), clock) }

        assertEquals(listOf(true, true), bed.unattended)
    }
}
