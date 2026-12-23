package com.novelrealm.mobile.feature.explore.sources

import com.novelrealm.mobile.core.data.source.ExtensionsFixture
import com.novelrealm.mobile.core.data.source.TestSite
import com.novelrealm.mobile.core.data.source.sources.SourceListRepository
import com.novelrealm.mobile.core.data.source.sources.SourceLanguages
import com.novelrealm.mobile.core.preference.settings.SourcePreferences
import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
import com.novelrealm.mobile.core.preference.store.plusAssign
import com.novelrealm.mobile.testing.MainDispatcherRule
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private val SITES = listOf(TestSite("alpha", "Alpha"), TestSite("zeta", "Zeta"))

class SourcesViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val preferences = SourcePreferences(InMemoryPreferenceStore(), deviceLanguage = "en")

    private suspend fun TestScope.viewModel(): SourcesViewModel {
        val extensions = ExtensionsFixture(SITES, folder.root, StandardTestDispatcher(testScheduler))
        val registry = extensions.registry(preferences.addedExtensions, backgroundScope)

        extensions.index.current()
        SITES.forEach { preferences.addedExtensions += it.key }
        runCurrent()

        return SourcesViewModel(SourceListRepository(registry, preferences))
    }

    private fun SourcesViewModel.rows() = uiState.value.items.map {
        when (it) {
            is SourceListItem.Header -> "# ${it.language}"
            is SourceListItem.Item -> it.source.name
        }
    }

    private fun SourcesViewModel.source(name: String) =
        uiState.value.items.filterIsInstance<SourceListItem.Item>().first { it.source.name == name }.source

    @Test
    fun thePinnedSourcesFormTheirOwnGroup() = runTest {
        val model = viewModel()

        runCurrent()

        val before = model.rows()

        model.onAction(SourcesAction.TogglePin(model.source("Zeta").id))
        runCurrent()

        assertEquals(listOf("# en", "Alpha", "Zeta"), before)
        assertEquals(listOf("# ${SourceLanguages.PINNED}", "Zeta", "# en", "Alpha"), model.rows())
    }

    @Test
    fun hidingASourceFromItsDialogClosesTheDialog() = runTest {
        val model = viewModel()

        runCurrent()
        model.onAction(SourcesAction.ShowOptions(model.source("Alpha")))

        val shown = model.uiState.value.options?.name

        model.onAction(SourcesAction.Hide(model.source("Alpha").id))
        runCurrent()

        assertEquals("Alpha", shown)
        assertNull(model.uiState.value.options)
        assertEquals(listOf("# en", "Zeta"), model.rows())
    }

    @Test
    fun sourcesAllHiddenAreStillAddedSoTheEmptyListOffersTheFilter() = runTest {
        val model = viewModel()

        runCurrent()
        listOf("Alpha", "Zeta").map { model.source(it).id }.forEach { model.onAction(SourcesAction.Hide(it)) }
        runCurrent()

        assertTrue(model.uiState.value.isEmpty)
        assertTrue(model.uiState.value.anyAdded)
    }
}
