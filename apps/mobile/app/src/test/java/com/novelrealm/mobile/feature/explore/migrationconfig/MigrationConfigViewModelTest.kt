package com.novelrealm.mobile.feature.explore.migrationconfig

import com.novelrealm.mobile.core.data.migration.MigrationTestbed
import com.novelrealm.mobile.core.data.migration.settings.MigrationFlag
import com.novelrealm.mobile.core.data.migration.settings.MigrationSearchSettings
import com.novelrealm.mobile.core.preference.store.plusAssign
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

class MigrationConfigViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var testbed: MigrationTestbed

    private suspend fun TestScope.started(): MigrationTestbed {
        testbed = MigrationTestbed(folder.root, StandardTestDispatcher(testScheduler), backgroundScope)
        testbed.start()
        runCurrent()

        return testbed
    }

    private suspend fun TestScope.viewModel(): MigrationConfigViewModel {
        val model = MigrationConfigViewModel(testbed.candidates, testbed.preferences)

        runCurrent()
        model.uiState.first { !it.isLoading }

        return model
    }

    private fun MigrationConfigViewModel.names(selected: Boolean) =
        (if (selected) uiState.value.selected else uiState.value.available).map { it.source.entry.name }

    private suspend fun saved() = testbed.preferences.migrationSources.get().map { id ->
        testbed.registry.get(id)?.name
    }

    @Test
    fun theSourcesSavedLastComeFirstInTheirOrder() = runTest {
        started().preferences.migrationSources.set(listOf(testbed.sourceId("Gamma"), testbed.sourceId("Alpha")))

        val model = viewModel()

        assertEquals(listOf("Gamma", "Alpha"), model.names(selected = true))
        assertEquals(listOf("Beta"), model.names(selected = false))
    }

    @Test
    fun aFirstMigrationSelectsThePinnedSourcesElseTheVisibleOnes() = runTest {
        started().preferences.disabledSources += testbed.sourceId("Alpha").toString()

        val visible = viewModel().names(selected = true)

        testbed.preferences.pinnedSources += testbed.sourceId("Gamma").toString()

        assertEquals(listOf("Beta", "Gamma"), visible)
        assertEquals(listOf("Gamma"), viewModel().names(selected = true))
    }

    @Test
    fun theSelectionsAndTheDragAreSavedAsTheyChange() = runTest {
        started().preferences.disabledSources += testbed.sourceId("Beta").toString()

        val model = viewModel()

        model.onAction(MigrationConfigAction.Select(SourceSelection.All))
        model.onAction(MigrationConfigAction.Reorder(from = 0, to = 2))

        val dragged = saved()

        model.onAction(MigrationConfigAction.Select(SourceSelection.Enabled))
        model.onAction(MigrationConfigAction.ToggleSource(testbed.sourceId("Gamma")))

        assertEquals(listOf("Gamma", "Beta", "Alpha"), dragged)
        assertEquals(listOf("Alpha"), saved())
        assertEquals(listOf("Alpha"), model.names(selected = true))
    }

    @Test
    fun theDataCarriedAndTheSearchOptionsAreSaved() = runTest {
        started()

        val model = viewModel()
        val search = MigrationSearchSettings(hideUnmatched = true, hideWithoutUpdates = false, deepSearch = true,
            prioritizeByChapters = false)

        model.onAction(MigrationConfigAction.ToggleFlag(MigrationFlag.Chapters))
        model.onAction(MigrationConfigAction.ChangeSearch(search))

        val others = MigrationFlag.entries.toSet() - MigrationFlag.Chapters

        assertEquals(others, model.uiState.value.flags)
        assertEquals(others, testbed.preferences.migrationFlags.get())
        assertEquals(search, testbed.preferences.searchSettings())
    }
}
