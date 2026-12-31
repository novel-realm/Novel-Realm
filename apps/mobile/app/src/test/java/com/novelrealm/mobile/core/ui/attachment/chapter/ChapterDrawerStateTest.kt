package com.novelrealm.mobile.core.ui.attachment.chapter

import com.novelrealm.mobile.core.preference.chapter.ChapterFlagChange
import com.novelrealm.mobile.core.preference.chapter.ChapterSettings
import com.novelrealm.mobile.core.preference.checkbox.TriStateFilter
import com.novelrealm.mobile.core.ui.attachment.drawer.SelectedChapter
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChapterDrawerStateTest {
    @Test
    fun fiveThousandChaptersOpenAroundTheReaderAndSearchReusesTheSortedSnapshot() = runTest {
        val rows = (5_000 downTo 1).map { option(it) }
        var reads = 0
        var sorts = 0
        val state = ChapterDrawerState(this, StandardTestDispatcher(testScheduler), flow {
            reads++
            emit(ChapterIndex(1_042) { sorts++; rows })
        })

        advanceUntilIdle()

        val initial = checkNotNull(state.search.rows)
        state.search.update("1")
        state.search.update("10")
        state.search.update("104")
        advanceUntilIdle()

        val found = checkNotNull(state.search.rows)
        state.search.update("")
        advanceUntilIdle()

        assertEquals(5_000, initial.size)
        assertEquals(1_042L, initial[initial.opening + 3].chapter.chapterId)
        assertEquals(0, found.opening)
        assertEquals(104L, found[0].chapter.chapterId)
        assertSame(rows.first { it.chapter.chapterId == 1_049L }, found[1])
        assertEquals(5_000, state.search.rows?.size)
        assertEquals(1, reads)
        assertEquals(1, sorts)
    }

    @Test
    fun titleAndDecimalSearchKeepUnnumberedAndFractionalRows() {
        val interlude = ChapterOption(SelectedChapter(8, "La digue", 12.100000381469727), false)
        val preface = ChapterOption(SelectedChapter(3, "Préface", null), true)
        val index = ChapterIndex(null) { listOf(preface, interlude) }
        val settings = ChapterSettings(0)

        assertSame(preface, index.find(settings, "PREFACE")[0])
        assertSame(interlude, index.find(settings, "12.1")[0])
        assertEquals(1, index.find(settings, "12,1").size)
        assertSame(interlude, index.find(settings, "12,1")[0])
        assertEquals(0, index.find(settings, "absent").size)
    }

    @Test
    fun filtersApplyImmediatelyAndSortingFlipsWithoutReloading() = runTest {
        val rows = listOf(option(2), option(1))
        var loads = 0
        val state = ChapterDrawerState(this, StandardTestDispatcher(testScheduler), flow {
            loads++
            emit(ChapterIndex(null) { settings ->
                val kept = rows.filter { settings.unreadFilter == TriStateFilter.DISABLED || !it.read }

                if (settings.sortDescending()) kept else kept.reversed()
            })
        })

        advanceUntilIdle()
        state.change(ChapterFlagChange.UnreadFilter(ChapterSettings.CHAPTER_SHOW_UNREAD))
        advanceUntilIdle()

        val filtered = checkNotNull(state.search.rows)
        state.change(ChapterFlagChange.ClearFilters)
        state.change(ChapterFlagChange.Sorting(ChapterSettings.CHAPTER_SORTING_NUMBER))
        advanceUntilIdle()

        val ascending = checkNotNull(state.search.rows)
        state.change(ChapterFlagChange.Sorting(ChapterSettings.CHAPTER_SORTING_NUMBER))
        advanceUntilIdle()

        assertEquals(1, filtered.size)
        assertFalse(filtered[0].read)
        assertTrue(ascending[0].read)
        assertFalse(state.settings.chaptersFiltered(false))
        assertTrue(state.settings.sortDescending())
        assertEquals(2, state.search.rows?.size)
        assertEquals(1, loads)
    }

    @Test
    fun retryKeepsTheQueryTypedWhileTheListWasUnavailable() = runTest {
        var failed = true
        val search = ChapterDrawerState(this, StandardTestDispatcher(testScheduler), flow {
            if (!failed) emit(ChapterIndex(null) { listOf(option(1), option(2)) })
        }).search

        advanceUntilIdle()

        val first = search.failed
        search.update("2")
        failed = false
        search.retry()
        advanceUntilIdle()

        assertTrue(first)
        assertFalse(search.failed)
        assertEquals(1, search.rows?.size)
        assertEquals(2L, search.rows?.get(0)?.chapter?.chapterId)
    }

    @Test
    fun theCurrentQueryFindsANewChapterWithoutClosingTheDrawer() = runTest {
        val next = CompletableDeferred<Unit>()
        val search = ChapterDrawerState(this, StandardTestDispatcher(testScheduler), flow {
            emit(ChapterIndex(null) { listOf(option(1)) })
            next.await()
            emit(ChapterIndex(null) { listOf(option(1), option(12)) })
        }).search

        advanceUntilIdle()
        assertEquals(1, search.rows?.size)
        search.update("12")
        advanceUntilIdle()
        assertEquals(0, search.rows?.size)

        next.complete(Unit)
        advanceUntilIdle()

        assertEquals("12", search.query)
        assertEquals(12L, search.rows?.get(0)?.chapter?.chapterId)
    }

    @Test
    fun reopeningRestoresTheNovelsFiltersAndTitleOrderWithoutKeepingItsSearch() = runTest {
        val session = ChapterDrawerChoices()
        val worker = StandardTestDispatcher(testScheduler)
        val rows = flowOf(ChapterIndex(null) { listOf(option(1)) })

        fun open(id: Long) = ChapterDrawerState(this, worker, rows, session.forNovel(id))

        val first = open(1)
        first.change(ChapterFlagChange.DownloadedFilter(ChapterSettings.CHAPTER_SHOW_DOWNLOADED))
        first.change(ChapterFlagChange.Sorting(ChapterSettings.CHAPTER_SORTING_ALPHABET))
        first.search.update("12")

        val other = open(2)
        val again = open(1)

        assertEquals(ChapterSettings.CHAPTER_SORTING_NUMBER, other.settings.sorting)
        assertFalse(other.settings.chaptersFiltered(false))
        assertEquals(ChapterSettings.CHAPTER_SORTING_ALPHABET, again.settings.sorting)
        assertEquals(TriStateFilter.ENABLED_IS, again.settings.downloadedFilter(false))
        assertEquals("", again.search.query)
    }

    private fun option(number: Int) = ChapterOption(SelectedChapter(number.toLong(), "Title", number.toDouble()),
        read = number == 1)
}
