package com.novelrealm.mobile.core.ui.attachment.novel

import com.novelrealm.mobile.core.database.SEED_TIME
import com.novelrealm.mobile.core.ui.attachment.drawer.SelectedNovel
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NovelDrawerStateTest {
    private val recentlyRead = (1L..6L).map {
        NovelOption(SelectedNovel(it, "Book $it", null, null, "Writer"), null, it != 3L, SEED_TIME - it.hours)
    }

    private val kept = NovelOption(SelectedNovel(7, "Éclats", null, null, "Lou"), null, true, null)
    private val opened = NovelOption(SelectedNovel(8, "L’été", null, null, "Noël"), null, false, null)
    private val books = recentlyRead.reversed() + listOf(kept, opened, kept.copyAs(9, "Fables"))

    @Test
    fun recentReadsAreUniqueAndTheRestOfTheLibraryIsAlphabetical() = runTest {
        val state = NovelDrawerState(this, StandardTestDispatcher(testScheduler)) { books }

        advanceUntilIdle()

        val groups = checkNotNull(state.search.rows)

        assertEquals((1L..5L).toList(), groups.recent.map { it.book.novelId })
        assertEquals(listOf("Book 6", "Éclats", "Fables"), groups.library.map { it.book.title })
        assertTrue(groups.recent.none { it in groups.library })
        assertFalse(groups.searching)
    }

    @Test
    fun searchIncludesOpenedBooksAndAuthorsAndRestoresBothGroupsWhenCleared() = runTest {
        var loads = 0
        val state = NovelDrawerState(this, StandardTestDispatcher(testScheduler)) { loads++; books }

        state.search.update(" ETE ")
        advanceUntilIdle()

        val found = checkNotNull(state.search.rows)
        state.search.update("NOEL")
        advanceUntilIdle()

        val author = state.search.rows?.library
        state.search.update("book")
        advanceUntilIdle()

        val matches = state.search.rows?.library
        state.search.update("  ")
        advanceUntilIdle()

        assertTrue(found.searching)
        assertTrue(found.recent.isEmpty())
        assertEquals(listOf(opened), found.library)
        assertEquals(listOf(opened), author)
        assertEquals(recentlyRead, matches)
        assertEquals(5, state.search.rows?.recent?.size)
        assertEquals(1, loads)
    }

    @Test
    fun punctuationOnEitherSideDoesNotHideATitle() {
        val extra = kept.copyAs(10, "Extra's Descent")
        val index = NovelIndex(books + extra)

        assertEquals(listOf(extra), index.find("EXTRAS").library)
        assertEquals(listOf(extra), index.find("Extra’s").library)
        assertEquals(listOf(opened), index.find("l'ete").library)
        assertEquals(listOf(kept), index.find("e-clats").library)
    }

    @Test
    fun twoThousandBooksRemainReachableAfterAReadFailureAndRetry() = runTest {
        var fail = true
        val search = NovelDrawerState(this, StandardTestDispatcher(testScheduler)) {
            if (fail) error("storage unavailable")

            List(2_000) { kept.copyAs(it.toLong(), "Title $it") }
        }.search

        advanceUntilIdle()

        val failed = search.failed
        fail = false
        search.retry()
        advanceUntilIdle()

        val all = search.rows?.library?.size
        search.update("1999")
        advanceUntilIdle()

        val match = search.rows?.library?.single()?.book?.title
        search.update("absent")
        advanceUntilIdle()

        assertTrue(failed)
        assertFalse(search.failed)
        assertEquals(2_000, all)
        assertEquals("Title 1999", match)
        assertTrue(checkNotNull(search.rows).library.isEmpty())
    }

    private fun NovelOption.copyAs(id: Long, title: String) =
        NovelOption(book.copy(novelId = id, title = title), artwork, favorite, readAt)
}
