package com.novelrealm.mobile.feature.settings.library

import com.novelrealm.mobile.core.data.category.NewCategory
import com.novelrealm.mobile.core.data.library.LibraryTestbed
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.preference.library.LibraryPreferences
import com.novelrealm.mobile.core.preference.library.LibraryPreferences.ChapterSwipe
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

class SettingsLibraryViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private suspend fun TestScope.shown(): Pair<LibraryTestbed, SettingsLibraryViewModel> {
        val testbed = LibraryTestbed(DatabaseFixture.open(), folder.root, mainDispatcherRule.dispatcher,
            backgroundScope)
        val viewModel = SettingsLibraryViewModel(testbed.component.categoryEditRepository, testbed.libraryPreferences)

        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()

        return testbed to viewModel
    }

    @Test
    fun theDefaultCategoryIsAskedForOrKeptByItsUuid() = runTest {
        val (testbed, viewModel) = shown()

        testbed.categoryRepository.insert(NewCategory("Summer", 0))
        runCurrent()

        val summer = viewModel.uiState.value.categories.single()

        viewModel.onAction(SettingsLibraryAction.SetDefaultCategory(summer.uuid))

        assertEquals(CategoryDefault(ask = false, defaultCategory = summer.uuid),
            viewModel.uiState.value.categoryDefault)

        viewModel.onAction(SettingsLibraryAction.SetDefaultCategory(ASK_CATEGORY))

        assertTrue(testbed.libraryPreferences.askCategory.get())
        assertEquals(summer.uuid, testbed.libraryPreferences.defaultCategory.get())
    }

    @Test
    fun theAutomaticUpdateIsAPreferenceOfThePhoneAlone() = runTest {
        val (testbed, viewModel) = shown()
        val preferences = testbed.libraryPreferences

        assertEquals(0, viewModel.uiState.value.update.intervalHours)

        viewModel.onAction(SettingsLibraryAction.SetUpdateInterval(24))
        viewModel.onAction(SettingsLibraryAction.SetDeviceRestrictions(setOf(LibraryPreferences.DEVICE_ONLY_ON_WIFI)))
        viewModel.onAction(SettingsLibraryAction.SetUpdateCategories(setOf("1"), setOf("0")))
        viewModel.onAction(SettingsLibraryAction.SetRefreshMetadata(true))

        assertEquals(24, preferences.autoUpdateInterval.get())
        assertEquals(setOf(LibraryPreferences.DEVICE_ONLY_ON_WIFI), preferences.autoUpdateDeviceRestrictions.get())
        assertEquals(setOf("1") to setOf("0"), preferences.updateCategories.get() to
            preferences.updateCategoriesExclude.get())
        assertTrue(viewModel.uiState.value.update.refreshMetadata)
    }

    @Test
    fun eachSwipeKeepsItsOwnChoice() = runTest {
        val (testbed, viewModel) = shown()
        val preferences = testbed.libraryPreferences

        assertEquals(ChapterBehavior(ChapterSwipe.ToggleBookmark, ChapterSwipe.ToggleRead),
            viewModel.uiState.value.behavior)

        viewModel.onAction(SettingsLibraryAction.SetSwipeToStart(ChapterSwipe.Download))
        viewModel.onAction(SettingsLibraryAction.SetSwipeToEnd(ChapterSwipe.Disabled))
        runCurrent()

        assertEquals(ChapterSwipe.Download, preferences.swipeToStartAction.get())
        assertEquals(ChapterSwipe.Disabled, preferences.swipeToEndAction.get())
        assertEquals(ChapterBehavior(ChapterSwipe.Download, ChapterSwipe.Disabled), viewModel.uiState.value.behavior)
    }

    @Test
    fun duplicateChoicesAndMissingIndicatorsAreIndependent() = runTest {
        val (bed, viewModel) = shown()
        val preferences = bed.libraryPreferences
        val choices = setOf(LibraryPreferences.MARK_DUPLICATE_CHAPTER_READ_EXISTING,
            LibraryPreferences.MARK_DUPLICATE_CHAPTER_READ_NEW)

        assertEquals(emptySet<String>(), viewModel.uiState.value.behavior.markDuplicates)
        assertFalse(viewModel.uiState.value.behavior.hideMissing)

        viewModel.onAction(SettingsLibraryAction.SetMarkDuplicates(choices))
        viewModel.onAction(SettingsLibraryAction.SetHideMissing(true))
        runCurrent()

        assertEquals(choices, preferences.markDuplicateReadChapterAsRead.get())
        assertTrue(preferences.hideMissingChapters.get())
        assertEquals(choices, viewModel.uiState.value.behavior.markDuplicates)

        viewModel.onAction(SettingsLibraryAction.SetMarkDuplicates(emptySet()))
        runCurrent()

        assertEquals(emptySet<String>(), viewModel.uiState.value.behavior.markDuplicates)
        assertTrue(viewModel.uiState.value.behavior.hideMissing)
    }

    @Test
    fun theCountOfTheRecentsTabCanBeHidden() = runTest {
        val (testbed, viewModel) = shown()

        assertTrue(viewModel.uiState.value.update.showUpdatesCount)

        viewModel.onAction(SettingsLibraryAction.SetShowUpdatesCount(false))
        runCurrent()

        assertFalse(testbed.libraryPreferences.newShowUpdatesCount.get())
        assertFalse(viewModel.uiState.value.update.showUpdatesCount)
    }

    @Test
    fun turningTheCategoriesOwnOrderOffGivesThemTheLibrarysBack() = runTest {
        val (testbed, viewModel) = shown()

        testbed.categoryRepository.insert(NewCategory("Summer", 0))
        testbed.libraryPreferences.sortingMode.set(LibrarySort(LibrarySort.Type.DateAdded,
            LibrarySort.Direction.Descending))
        viewModel.onAction(SettingsLibraryAction.SetCategorizedDisplay(true))
        viewModel.onAction(SettingsLibraryAction.SetCategorizedDisplay(false))
        runCurrent()

        assertFalse(viewModel.uiState.value.categorizedDisplay)
        assertEquals(LibrarySort.Type.DateAdded, testbed.categories().getValue("Summer").sort.type)
    }

    @Test
    fun theSummaryOfTheUpdatedCategoriesNamesThemOrSaysAllOrNone() {
        val categories = mapOf("0" to "Default", "1" to "Summer", "2" to "Winter")
        val words = "All" to "None"

        assertEquals("All" to "None", categoriesSummary(categories, emptySet(), emptySet(), words))
        assertEquals("Summer" to "Default, Winter", categoriesSummary(categories, setOf("1"), setOf("0", "2"), words))
        assertEquals("None" to "All", categoriesSummary(categories, emptySet(), setOf("0", "1", "2"), words))
    }
}
