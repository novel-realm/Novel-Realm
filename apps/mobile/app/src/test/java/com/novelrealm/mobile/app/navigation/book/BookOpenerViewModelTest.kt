package com.novelrealm.mobile.app.navigation.book

import com.novelrealm.mobile.core.data.catalog.novelRefResponse
import com.novelrealm.mobile.core.data.communitybook.CommunityBookOpener
import com.novelrealm.mobile.core.data.communitybook.CommunityBookRepository
import com.novelrealm.mobile.core.data.communitybook.CommunityNovel
import com.novelrealm.mobile.core.data.communitybook.OpenedBook
import com.novelrealm.mobile.core.data.communitybook.ResolveChapterRef
import com.novelrealm.mobile.core.data.communitybook.ResolveNovelRef
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.database.write.NovelWriteLocks
import com.novelrealm.mobile.feature.novel.overview.NovelRoute
import com.novelrealm.mobile.feature.reader.chapter.NO_COMMENT
import com.novelrealm.mobile.feature.reader.chapter.ReaderRoute
import com.novelrealm.mobile.testing.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class BookOpenerViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private suspend fun viewModel(): BookOpenerViewModel {
        val fixture = DatabaseFixture.open()
        val books = CommunityBookRepository(fixture.handler, NovelWriteLocks())
        val novels = ResolveNovelRef(books) { null }

        return BookOpenerViewModel(CommunityBookOpener(novels, ResolveChapterRef(books, novels)))
    }

    @Test
    fun aBookResolvedOpensOnceAndThenLeavesTheState() = runTest {
        val model = viewModel()

        model.onAction(BookOpenerAction.Open(CommunityNovel(7, novelRefResponse(7))))

        val target = model.uiState.value.target
        model.onAction(BookOpenerAction.Shown(checkNotNull(target)))

        assertTrue(target.book is OpenedBook.Novel)
        assertNull(model.uiState.value.target)
        assertFalse(model.uiState.value.missing)
    }

    @Test
    fun aBookTheServerCannotLocateSaysSoOnce() = runTest {
        val model = viewModel()

        model.onAction(BookOpenerAction.Open(CommunityNovel(8)))

        val missing = model.uiState.value.missing
        model.onAction(BookOpenerAction.MissingShown)

        assertTrue(missing)
        assertFalse(model.uiState.value.missing)
        assertNull(model.uiState.value.target)
    }

    @Test
    fun aNovelOpensItsPageAndAChapterTheReaderAtThePlaceAsked() {
        assertEquals(NovelRoute(4, fromSource = false), OpenedBook.Novel(4).route())
        assertEquals(ReaderRoute(9, 2, 5, "anchor"), OpenedBook.Chapter(9, 2, 5, "anchor").route())
        assertEquals(ReaderRoute.discussion(9), OpenedBook.Chapter(9, openComments = true).route())
        assertEquals(ReaderRoute(9, commentId = NO_COMMENT), ReaderRoute.discussion(9))
        assertEquals(ReaderRoute(9), OpenedBook.Chapter(9).route())
        assertEquals(ReaderRoute(9, 2, quoteId = 6), OpenedBook.Chapter(9, 2, quoteId = 6).route())
    }
}
