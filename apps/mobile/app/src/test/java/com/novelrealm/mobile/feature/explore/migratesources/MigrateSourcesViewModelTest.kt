package com.novelrealm.mobile.feature.explore.migratesources

import com.novelrealm.mobile.core.data.migration.MigrationTestbed
import com.novelrealm.mobile.core.data.sourcedb.GetSourcesWithFavoriteCount
import com.novelrealm.mobile.core.data.sourcedb.SetMigrateSorting
import com.novelrealm.mobile.core.database.novel
import com.novelrealm.mobile.testing.MainDispatcherRule
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MigrateSourcesViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    /** A library of one novel on « alpha » and two on « beta », and the Migrate tab over it. */
    private suspend fun TestScope.viewModel(): MigrateSourcesViewModel {
        val testbed = MigrationTestbed(folder.root, StandardTestDispatcher(testScheduler), backgroundScope)
        val rows = testbed.rows
        val alpha = rows.sources.ensureSource("alpha")
        val beta = rows.sources.ensureSource("beta")

        testbed.start()
        rows.fixture.novel("One", alpha)
        rows.fixture.novel("Two", beta)
        rows.fixture.novel("Three", beta)
        rows.fixture.novel("Browsed", beta, favorite = false)

        val model = MigrateSourcesViewModel(GetSourcesWithFavoriteCount(rows.library, rows.sources,
            testbed.preferences), SetMigrateSorting(testbed.preferences), testbed.preferences, testbed.registry)

        runCurrent()
        model.uiState.first { !it.isLoading && it.items.isNotEmpty() }

        return model
    }

    private suspend fun MigrateSourcesViewModel.listed(): List<Pair<String, Int>> {
        val state = uiState.first { !it.isLoading }

        return state.items.map { it.siteKey to it.count }
    }

    @Test
    fun theSourcesOfTheLibraryComeWithTheCountOfTheirNovelsByName() = runTest {
        val model = viewModel()

        assertEquals(listOf("alpha" to 1, "beta" to 2), model.listed())
    }

    @Test
    fun theSortingTogglesBetweenTheNameAndTheCountInBothDirections() = runTest {
        val model = viewModel()

        model.onAction(MigrateSourcesAction.ToggleSortMode)
        model.onAction(MigrateSourcesAction.ToggleSortDirection)
        runCurrent()

        assertEquals(listOf("beta" to 2, "alpha" to 1), model.listed())

        model.onAction(MigrateSourcesAction.ToggleSortMode)
        runCurrent()

        assertEquals(listOf("beta" to 2, "alpha" to 1), model.listed())
    }
}
