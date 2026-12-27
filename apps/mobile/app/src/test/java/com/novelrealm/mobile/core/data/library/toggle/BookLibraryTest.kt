package com.novelrealm.mobile.core.data.library.toggle

import app.cash.turbine.test
import com.novelrealm.mobile.core.data.catalog.novelRefResponse
import com.novelrealm.mobile.core.data.category.CategoryRepository
import com.novelrealm.mobile.core.data.category.NewCategory
import com.novelrealm.mobile.core.data.category.NovelCategoryRepository
import com.novelrealm.mobile.core.data.communitybook.CommunityBooks
import com.novelrealm.mobile.core.data.communitybook.CommunityBooksInput
import com.novelrealm.mobile.core.data.communitybook.CommunityNovel
import com.novelrealm.mobile.core.preference.chapter.ChapterSettings
import com.novelrealm.mobile.core.data.source.browse.BrowseFavoriteRepository
import com.novelrealm.mobile.core.data.source.browse.BrowseRowsFixture
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.database.write.NovelWriteLocks
import com.novelrealm.mobile.core.ui.favorite.BookLibraryAction
import com.novelrealm.mobile.core.ui.favorite.FavoriteQuestion
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BookLibraryTest {
    @get:Rule val folder = TemporaryFolder()

    private lateinit var rows: BrowseRowsFixture
    private lateinit var repository: BrowseFavoriteRepository
    private val book = CommunityNovel(7, novelRefResponse(7, "A River"))

    private suspend fun TestScope.library(): BookLibrary {
        rows = BrowseRowsFixture(DatabaseFixture.open(), folder.newFolder())
        repository = BrowseFavoriteRepository(rows.favorites, StandardTestDispatcher(testScheduler))

        val books = CommunityBooks(CommunityBooksInput(rows.fixture.handler, NovelWriteLocks(),
            { error("Unexpected network lookup") }, { _, _ -> }, {}))

        return BookLibrary(books, repository, this) { error("Unexpected notice") }
    }

    private fun BookLibrary.addAction(novel: CommunityNovel = book) =
        (action(novel, emptySet()) as BookLibraryAction.Add).onAdd

    @Test
    fun aRepeatedTapAddsOnceAndEveryEditionFollowsTheLibraryLive() = runTest {
        val library = library()
        val tap = library.addAction()
        val other = book.copy(ref = novelRefResponse(8).copy(novelId = book.serverNovelId))
        rows.preferences.sortChapterBySourceOrNumber.set(ChapterSettings.CHAPTER_SORTING_NUMBER)

        assertNull(library.action(book, null))
        library.favoriteWorks.test {
            assertTrue(awaitItem().isEmpty())
            tap()
            tap()

            val works = awaitItem()
            testScheduler.runCurrent()

            val stored = rows.novels.getNovelById(rows.linkRequests.single())

            assertEquals(BookLibraryAction.InLibrary, library.action(other, works))
            assertEquals(ChapterSettings.CHAPTER_SORTING_NUMBER,
                stored.chapterFlags and ChapterSettings.CHAPTER_SORTING_MASK)

            tap()
            testScheduler.runCurrent()
            assertEquals(listOf(stored.id), rows.linkRequests)

            repository.toggle(stored)

            assertTrue(library.action(book, awaitItem()) is BookLibraryAction.Add)
        }
    }

    @Test
    fun explorerAsksAboutTheDuplicateBeforeTheCategoryAndAppliesTheSelection() = runTest {
        val library = library()
        val categories = CategoryRepository(rows.fixture.handler)
        library.addAction(CommunityNovel(8, novelRefResponse(8, "A River")))()
        testScheduler.runCurrent()
        categories.insertAll(listOf(NewCategory("Summer", 0)))

        library.addAction()()
        testScheduler.runCurrent()

        val duplicate = library.prompt.value.question as FavoriteQuestion.Duplicates
        val events = library.events({}, { _, _ -> }, {})
        events.onDismiss()
        events.onAddDuplicate(duplicate)
        testScheduler.runCurrent()

        val choose = library.prompt.value.question as FavoriteQuestion.Categories
        val summer = categories.getAll().single { it.name == "Summer" }
        events.onDismiss()
        events.onChoose(choose, listOf(summer.id))
        testScheduler.runCurrent()

        val assigned = NovelCategoryRepository(rows.fixture.handler).getCategoriesByNovelId(choose.novelId)

        assertEquals(setOf(7L, 8L), library.favoriteWorks.first())
        assertEquals(summer.id, assigned.single().id)
        assertNull(library.prompt.value.question)
    }
}
