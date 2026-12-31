package com.novelrealm.mobile.core.data.libraryupdate.work

import com.novelrealm.mobile.core.data.category.Category
import com.novelrealm.mobile.core.data.libraryupdate.LibraryUpdateTestbed
import com.novelrealm.mobile.core.data.libraryupdate.chapterOf
import com.novelrealm.mobile.core.data.libraryupdate.edition
import com.novelrealm.mobile.core.data.libraryupdate.entry
import com.novelrealm.mobile.core.data.libraryupdate.libraryNovel
import com.novelrealm.mobile.core.data.serverlist.EditionCursor
import com.novelrealm.mobile.core.data.source.novel.UpdateStrategy
import com.novelrealm.mobile.core.preference.library.LibraryPreferences
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryUpdateWorkerTest {

    @Test
    fun theRestrictionsLeaveOutTheNovelsTheSettingsSkip() = runTest {
        val bed = LibraryUpdateTestbed(listOf(entry(libraryNovel(1)), entry(libraryNovel(2), read = 4)))

        bed.preferences.autoUpdateNovelRestrictions.set(setOf(LibraryPreferences.NOVEL_HAS_UNREAD))
        bed.job(testScheduler.timeSource).run(UpdateRequest(periodic = false))

        assertEquals(listOf(1L), bed.asked.map { it.novel.id })
    }

    @Test
    fun aShelfTheAccountNoLongerHasLeavesTheUpdateToTheWholeLibrary() = runTest {
        val summer = Category(1, "0b6c2f0e-6f0a-4d0e-9a51-0d8a3f6f1c11", "Summer", 0, 0)
        val bed = LibraryUpdateTestbed(listOf(entry(libraryNovel(1)).copy(categories = listOf(1L)),
            entry(libraryNovel(2))))

        bed.preferences.updateCategories.set(setOf(summer.settingKey))
        bed.categories = listOf(summer)
        bed.job(testScheduler.timeSource).run(UpdateRequest(periodic = false))
        assertEquals(listOf(1L), bed.asked.map { it.novel.id })

        bed.categories = emptyList()
        bed.job(testScheduler.timeSource).run(UpdateRequest(periodic = false))
        assertEquals(listOf(1L, 1L, 2L), bed.asked.map { it.novel.id }.sorted())
    }

    @Test
    fun aNovelWhoseSiteListIsIncompleteIsAlwaysChecked() = runTest {
        val fetchedOnce = libraryNovel(3, complete = false).copy(updateStrategy = UpdateStrategy.ONLY_FETCH_ONCE)
        val behind = entry(libraryNovel(2, complete = false), read = 4)
        val bed = LibraryUpdateTestbed(listOf(entry(libraryNovel(1)), behind, entry(fetchedOnce)))

        bed.preferences.autoUpdateNovelRestrictions.set(setOf(LibraryPreferences.NOVEL_HAS_UNREAD))
        bed.job(testScheduler.timeSource).run(UpdateRequest(periodic = false))

        assertEquals(listOf(1L, 2L, 3L), bed.asked.map { it.novel.id })
    }

    @Test
    fun fiveSourcesAreCheckedAtOnceAndOneNovelAtATimeWithinEach() = runTest {
        val library = (1L..7L).flatMap { source ->
            listOf(source * 10, source * 10 + 1).map { libraryNovel(it, source) }
        }

        val bed = LibraryUpdateTestbed(library.map { entry(it) }).apply { siteMillis = 100 }

        bed.job(testScheduler.timeSource).run(UpdateRequest(periodic = false))

        assertEquals(5, bed.calls.mostAtOnce)
        assertEquals(1, bed.calls.mostPerSource)
        assertEquals(14, bed.asked.size)
        assertEquals(400L, currentTime)
    }

    @Test
    fun theServerOnlyReceivesAndAnnouncesEditionsFromTheSiteQueue() = runTest {
        val included = Category(1, "a", "Summer", 0, 0)
        val excluded = Category(2, "b", "Winter", 1, 0)
        val library = listOf(
            entry(libraryNovel(1)).copy(categories = listOf(1L)),
            entry(libraryNovel(2)).copy(categories = listOf(1L, 2L)),
            entry(libraryNovel(3)),
            entry(libraryNovel(4), read = 4).copy(categories = listOf(1L)),
        )

        val bed = LibraryUpdateTestbed(library).apply {
            categories = listOf(included, excluded)
            preferences.updateCategories.set(setOf(included.settingKey))
            preferences.updateCategoriesExclude.set(setOf(excluded.settingKey))
            preferences.autoUpdateNovelRestrictions.set(setOf(LibraryPreferences.NOVEL_HAS_UNREAD))
            cursors = library.map { EditionCursor(it.novel.id, it.novel.id * 10) }
            serverEditions = cursors.map { edition(it.editionId, it.editionId + 1) }
        }

        bed.job(testScheduler.timeSource).run(UpdateRequest(periodic = true))

        assertEquals(listOf(1L), bed.asked.map { it.novel.id })
        assertEquals(listOf(10L), bed.requestedEditions)
        assertEquals(listOf(1L), bed.reports.single().updated.map { it.novel.id })
        assertEquals(1, bed.preferences.newUpdatesCount.get())
    }

    @Test
    fun theServerStepAnswersWithinItsBudgetWithoutDelayingTheSites() = runTest {
        val bed = LibraryUpdateTestbed(listOf(entry(libraryNovel(1)))).apply {
            siteMillis = 3_000
            serverMillis = 500
            cursors = listOf(EditionCursor(1, 10, 5))
            serverEditions = listOf(edition(10, 6))
        }

        bed.job(testScheduler.timeSource).run(UpdateRequest(periodic = true))

        assertEquals(3_000L, currentTime)
        assertEquals(1, bed.syncs)
        assertEquals(listOf(6L), bed.reports.single().updated.single().chapters.map { it.id })
        assertTrue(bed.logs.single().endsWith("answered true"))
    }

    @Test
    fun aLateServerIsLeftAfterTwoSecondsAndTheSitesAreAllChecked() = runTest {
        val bed = LibraryUpdateTestbed(listOf(entry(libraryNovel(1)), entry(libraryNovel(2, source = 2)))).apply {
            siteMillis = 100
            serverMillis = 5_000
            cursors = listOf(EditionCursor(1, 10, 5))
            serverEditions = listOf(edition(10, 6))
        }

        bed.job(testScheduler.timeSource).run(UpdateRequest(periodic = true))

        assertEquals(2_000L, currentTime)
        assertEquals(setOf(1L, 2L), bed.asked.map { it.novel.id }.toSet())
        assertEquals(emptyList<Any>(), bed.reports.single().updated)
        assertTrue(bed.logs.single().endsWith("answered false"))
    }

    @Test
    fun theServerChaptersAreAnnouncedWithTheSitesOnesEachOnce() = runTest {
        val bed = LibraryUpdateTestbed(listOf(entry(libraryNovel(1)), entry(libraryNovel(2, source = 2)))).apply {
            cursors = listOf(EditionCursor(1, 10, 100), EditionCursor(2, 20, 200))
            serverEditions = listOf(edition(10, 101, 102), edition(20, 201))
            siteChapters = { novel -> if (novel.id == 1L) listOf(chapterOf(1, 101)) else emptyList() }
        }

        bed.job(testScheduler.timeSource).run(UpdateRequest(periodic = true))

        val announced = bed.reports.single().updated.associate { it.novel.id to it.chapters.map { c -> c.id } }

        assertEquals(mapOf(1L to listOf(101L, 102L), 2L to listOf(201L)), announced)
        assertEquals(listOf(listOf(1L)), bed.linked)
        assertEquals(3, bed.preferences.newUpdatesCount.get())
    }

    @Test
    fun aRefreshTheMemberAsksForAlwaysAsksTheSites() = runTest {
        val bed = LibraryUpdateTestbed(listOf(entry(libraryNovel(1)), entry(libraryNovel(2)))).apply {
            cursors = listOf(EditionCursor(1, 10, 5))
            serverEditions = listOf(edition(10, 6))
        }

        bed.job(testScheduler.timeSource).run(UpdateRequest(periodic = false))

        assertEquals(0, bed.syncs)
        assertEquals(listOf(1L, 2L), bed.asked.map { it.novel.id })
        assertEquals(emptyList<String>(), bed.logs)
    }

    @Test
    fun theUpdateRunsSignedOutWithoutTheServer() = runTest {
        val bed = LibraryUpdateTestbed(listOf(entry(libraryNovel(1)))).apply {
            signedIn = false
            siteChapters = { listOf(chapterOf(it.id, 11)) }
        }

        bed.job(testScheduler.timeSource).run(UpdateRequest(periodic = true))

        assertEquals(0, bed.syncs)
        assertEquals(listOf(11L), bed.reports.single().updated.single().chapters.map { it.id })
        assertEquals(emptyList<List<Long>>(), bed.linked)
    }
}
