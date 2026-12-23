package com.novelrealm.mobile.feature.history.favorite

import com.novelrealm.mobile.core.data.category.CategoryRepository
import com.novelrealm.mobile.core.data.category.GetCategories
import com.novelrealm.mobile.core.data.category.NewCategory
import com.novelrealm.mobile.core.data.category.NovelCategoryRepository
import com.novelrealm.mobile.core.data.category.SetNovelCategories
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.chapterlookup.GetChaptersByNovelId
import com.novelrealm.mobile.core.data.cover.CoverCache
import com.novelrealm.mobile.core.data.library.favorite.GetDuplicateLibraryNovel
import com.novelrealm.mobile.core.data.library.favorite.LibraryFollowUps
import com.novelrealm.mobile.core.data.library.favorite.ToggleFavorite
import com.novelrealm.mobile.core.data.library.schedule.FetchInterval
import com.novelrealm.mobile.core.data.novel.LibraryRepository
import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.novelchange.UpdateNovel
import com.novelrealm.mobile.core.data.novellookup.GetNovel
import com.novelrealm.mobile.core.data.sourcedb.SourceRepository
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.database.novel
import com.novelrealm.mobile.core.preference.checkbox.CheckboxChoice
import com.novelrealm.mobile.core.preference.library.LibraryPreferences
import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
import com.novelrealm.mobile.core.ui.category.CategoryOption
import com.novelrealm.mobile.testing.MainDispatcherRule
import kotlin.io.path.createTempDirectory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class HistoryFavoriteViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val asked = mutableListOf<Long>()

    private fun DatabaseFixture.viewModel(novelId: Long): HistoryFavoriteViewModel {
        val novels = NovelRepository(handler)
        val updateNovel = UpdateNovel(novels, FetchInterval(GetChaptersByNovelId(ChapterRepository(handler))))
        val categories = NovelCategoryRepository(handler)
        val toggle = ToggleFavorite(updateNovel, GetDuplicateLibraryNovel(LibraryRepository(handler)),
            GetCategories(CategoryRepository(handler), categories), SetNovelCategories(categories),
            LibraryPreferences(InMemoryPreferenceStore()),
            LibraryFollowUps(CoverCache { createTempDirectory().toFile() }) { asked += it })

        return HistoryFavoriteViewModel(novelId, GetNovel(novels), toggle, SourceRepository(handler))
    }

    private suspend fun HistoryFavoriteViewModel.settled() = uiState.first { it != HistoryFavoriteUiState.Working }

    private suspend fun DatabaseFixture.isFavorite(novelId: Long) =
        NovelRepository(handler).getNovelById(novelId).favorite

    @Test
    fun aNovelOutsideTheLibraryJoinsItAtOnceAndAsksForItsServerIds() = runTest {
        val fixture = DatabaseFixture.open()
        val novel = fixture.novel(favorite = false)
        val viewModel = fixture.viewModel(novel.id)

        viewModel.onAction(HistoryFavoriteAction.Start)

        assertEquals(HistoryFavoriteUiState.Done, viewModel.settled())
        assertTrue(fixture.isFavorite(novel.id))
        assertEquals(listOf(novel.id), asked)
    }

    @Test
    fun aNovelAlreadyInTheLibraryStaysThere() = runTest {
        val fixture = DatabaseFixture.open()
        val novel = fixture.novel(favorite = true)
        val viewModel = fixture.viewModel(novel.id)

        viewModel.onAction(HistoryFavoriteAction.Start)

        assertEquals(HistoryFavoriteUiState.Done, viewModel.settled())
        assertTrue(fixture.isFavorite(novel.id))
        assertTrue(asked.isEmpty())
    }

    @Test
    fun aNovelOfTheSameTitleInTheLibraryIsShownBeforeTheNovelIsAddedAnyway() = runTest {
        val fixture = DatabaseFixture.open()
        val kept = fixture.novel("A River", sourceId = 1, favorite = true)
        val novel = fixture.novel("A River", sourceId = 2, favorite = false)
        val viewModel = fixture.viewModel(novel.id)

        viewModel.onAction(HistoryFavoriteAction.Start)

        val duplicates = (viewModel.settled() as HistoryFavoriteUiState.Duplicates).duplicates

        assertEquals(listOf(kept.id to "A River"), duplicates.map { it.id to it.title })

        viewModel.onAction(HistoryFavoriteAction.AddAnyway)

        assertEquals(HistoryFavoriteUiState.Done, viewModel.settled())
        assertTrue(fixture.isFavorite(novel.id))
    }

    @Test
    fun theMemberChoosesTheCategoriesOfTheNovelWhenThereAreAny() = runTest {
        val fixture = DatabaseFixture.open()
        val categories = CategoryRepository(fixture.handler)
        val novel = fixture.novel(favorite = false)
        val viewModel = fixture.viewModel(novel.id)

        categories.insertAll(listOf(NewCategory("Summer", 0), NewCategory("Winter", 0)))

        val (summer, winter) = categories.getAll().filterNot { it.isSystemCategory }

        viewModel.onAction(HistoryFavoriteAction.Start)

        val asked = viewModel.settled() as HistoryFavoriteUiState.AskCategories

        assertEquals(listOf(CheckboxChoice.State.None(CategoryOption(summer.id, "Summer")),
            CheckboxChoice.State.None(CategoryOption(winter.id, "Winter"))), asked.selection)

        viewModel.onAction(HistoryFavoriteAction.ConfirmCategories(listOf(winter.id)))

        assertEquals(HistoryFavoriteUiState.Done, viewModel.settled())
        assertTrue(fixture.isFavorite(novel.id))
        assertEquals(listOf(winter.id),
            NovelCategoryRepository(fixture.handler).getCategoriesByNovelId(novel.id).map { it.id })
    }
}
