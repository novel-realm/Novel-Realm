package com.novelrealm.mobile.feature.library.settings

import com.novelrealm.mobile.core.data.category.NewCategory
import com.novelrealm.mobile.core.data.library.LibraryTestbed
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.preference.checkbox.TriStateFilter
import com.novelrealm.mobile.core.preference.library.LibraryDisplayMode
import com.novelrealm.mobile.core.preference.library.LibraryPreferences
import com.novelrealm.mobile.core.preference.library.LibrarySort
import com.novelrealm.mobile.feature.library.pipeline.sort
import com.novelrealm.mobile.testing.MainDispatcherRule
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LibrarySettingsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private suspend fun TestScope.shown(): Pair<LibraryTestbed, LibrarySettingsViewModel> {
        val testbed = LibraryTestbed(DatabaseFixture.open(), folder.root, mainDispatcherRule.dispatcher,
            backgroundScope)
        val viewModel = LibrarySettingsViewModel(testbed.component.shelfRepository, testbed.libraryPreferences,
            testbed.basePreferences)

        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()

        return testbed to viewModel
    }

    @Test
    fun theCustomIntervalFilterIsOfferedOnlyWhenPredictingReleases() = runTest {
        val (bed, viewModel) = shown()
        val restrictions = bed.libraryPreferences.autoUpdateNovelRestrictions

        assertFalse(restrictions.isSet())
        assertFalse(viewModel.uiState.value.item.skipOutsideReleasePeriod)

        restrictions.set(setOf(LibraryPreferences.NOVEL_OUTSIDE_RELEASE_PERIOD))
        runCurrent()

        assertTrue(viewModel.uiState.value.item.skipOutsideReleasePeriod)

        restrictions.set(emptySet())
        runCurrent()

        assertFalse(viewModel.uiState.value.item.skipOutsideReleasePeriod)
    }

    @Test
    fun aFilterGoesFromOffToKeptToLeftOutAndBack() = runTest {
        val (_, viewModel) = shown()
        val seen = (1..3).map {
            viewModel.onAction(LibrarySettingsAction.ToggleFilter(LibraryFilter.Unread))
            viewModel.uiState.value.item.filters.unread
        }

        assertEquals(listOf(TriStateFilter.ENABLED_IS, TriStateFilter.ENABLED_NOT, TriStateFilter.DISABLED), seen)
    }

    @Test
    fun theOrderIsTheLibrarysUntilTheCategoriesKeepTheirOwn() = runTest {
        val (testbed, viewModel) = shown()

        testbed.categoryRepository.insert(NewCategory("Summer", 0))

        val summer = testbed.categories().getValue("Summer")

        viewModel.onAction(LibrarySettingsAction.SetSort(summer.id, LibrarySort.Type.LastRead,
            LibrarySort.Direction.Descending))
        runCurrent()

        assertEquals(LibrarySort(LibrarySort.Type.LastRead, LibrarySort.Direction.Descending),
            testbed.libraryPreferences.sortingMode.get())

        testbed.libraryPreferences.categorizedDisplaySettings.set(true)
        viewModel.onAction(LibrarySettingsAction.SetSort(summer.id, LibrarySort.Type.UnreadCount,
            LibrarySort.Direction.Ascending))
        runCurrent()

        assertEquals(LibrarySort.Type.UnreadCount, testbed.categories().getValue("Summer").sort.type)
        assertEquals(LibrarySort.Type.LastRead, testbed.libraryPreferences.sortingMode.get().type)
    }

    @Test
    fun theSheetOpensOnThePreferencesAsTheyStand() = runTest {
        val testbed = LibraryTestbed(DatabaseFixture.open(), folder.root, mainDispatcherRule.dispatcher,
            backgroundScope)

        testbed.libraryPreferences.displayMode.set(LibraryDisplayMode.List)
        testbed.libraryPreferences.filterUnread.set(TriStateFilter.ENABLED_NOT)

        val viewModel = LibrarySettingsViewModel(testbed.component.shelfRepository, testbed.libraryPreferences,
            testbed.basePreferences)
        val state = viewModel.uiState.value

        assertEquals(LibraryDisplayMode.List, state.display.displayMode)
        assertEquals(TriStateFilter.ENABLED_NOT, state.item.filters.unread)
    }

    @Test
    fun theDisplayPageWritesTheModeTheColumnsAndTheBadges() = runTest {
        val (testbed, viewModel) = shown()

        viewModel.onAction(LibrarySettingsAction.SetDisplayMode(LibraryDisplayMode.List))
        viewModel.onAction(LibrarySettingsAction.SetColumns(landscape = true, columns = 6))
        viewModel.onAction(LibrarySettingsAction.Toggle(LibraryDisplayOption.LanguageBadge))
        viewModel.onAction(LibrarySettingsAction.Toggle(LibraryDisplayOption.CategoryTabs))

        val state = viewModel.uiState.value

        assertEquals(LibraryDisplayMode.List, state.display.displayMode)
        assertEquals(6, state.display.landscapeColumns)
        assertEquals(2, testbed.libraryPreferences.portraitColumns.get())
        assertTrue(state.item.languageBadge)
        assertFalse(state.display.showCategoryTabs)
    }
}
