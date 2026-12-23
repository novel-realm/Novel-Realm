package com.novelrealm.mobile.feature.explore.migratenovels

import androidx.lifecycle.SavedStateHandle
import com.novelrealm.mobile.core.data.library.favorite.GetFavorites
import com.novelrealm.mobile.core.data.novel.LibraryRepository
import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.novel.NovelUpdate
import com.novelrealm.mobile.core.data.sourcedb.SourceRepository
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.database.novel
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.ScreenshotApplication
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], application = ScreenshotApplication::class)
class MigrateNovelsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var fixture: DatabaseFixture

    /** The novels of « alpha » to migrate, over a library with novels on two sources and one browsed only. */
    private suspend fun viewModel(siteKey: String = "alpha"): Pair<MigrateNovelsViewModel, List<Long>> {
        fixture = DatabaseFixture.open()

        val sources = SourceRepository(fixture.handler)
        val alpha = sources.ensureSource("alpha")
        val ids = listOf(fixture.novel("river", alpha), fixture.novel("Bridge", alpha)).map { it.id }

        fixture.novel("Elsewhere", sources.ensureSource("beta"))
        fixture.novel("Browsed", alpha, favorite = false)

        val model = MigrateNovelsViewModel(GetFavorites(LibraryRepository(fixture.handler)), sources,
            SavedStateHandle(mapOf("siteKey" to siteKey)))

        return model to ids
    }

    @Test
    fun theLibraryNovelsOfTheSourceAreListedByTitle() = runTest {
        val (model, _) = viewModel()
        val state = model.uiState.first { !it.isLoading }

        assertEquals("alpha", state.sourceName)
        assertEquals(listOf("Bridge", "river"), state.novels.map { it.title })
    }

    @Test
    fun aNovelShowsTheCoverTheMemberGaveIt() = runTest {
        val (model, ids) = viewModel()

        NovelRepository(fixture.handler).update(NovelUpdate(ids.first()) { customCover = "sha" })

        val covers = model.uiState.first { state -> state.novels.any { it.cover?.customCover != null } }.novels

        assertEquals(mapOf("Bridge" to null, "river" to "sha"), covers.associate { it.title to it.cover?.customCover })
    }

    @Test
    fun theSelectionTogglesAndClears() = runTest {
        val (model, ids) = viewModel()

        model.uiState.first { !it.isLoading }
        ids.forEach { model.onAction(MigrateNovelsAction.ToggleSelection(it)) }
        model.onAction(MigrateNovelsAction.ToggleSelection(ids.first()))

        assertEquals(setOf(ids.last()), model.uiState.first { it.selection.size == 1 }.selection)

        model.onAction(MigrateNovelsAction.ClearSelection)

        assertEquals(false, model.uiState.first { it.selection.isEmpty() }.selectionMode)
    }

    @Test
    fun anUnknownSourceListsNothing() = runTest {
        val (model, _) = viewModel("gamma")

        assertEquals(emptyList<MigratableNovel>(), model.uiState.first { !it.isLoading }.novels)
    }
}
