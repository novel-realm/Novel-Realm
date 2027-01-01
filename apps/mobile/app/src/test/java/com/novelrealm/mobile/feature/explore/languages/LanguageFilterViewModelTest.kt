package com.novelrealm.mobile.feature.explore.languages

import androidx.lifecycle.SavedStateHandle
import com.novelrealm.mobile.core.data.source.ExtensionsFixture
import com.novelrealm.mobile.core.data.source.TestSite
import com.novelrealm.mobile.core.data.source.definition.ContentRating
import com.novelrealm.mobile.core.data.source.sources.SourceListRepository
import com.novelrealm.mobile.core.preference.settings.SourcePreferences
import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
import com.novelrealm.mobile.core.preference.store.plusAssign
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.ScreenshotApplication
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private val SITES = listOf(TestSite("alpha", "Alpha"), TestSite("zeta", "Zeta"),
    TestSite("lumiere", "Lumière", "fr", adult = true))

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], application = ScreenshotApplication::class)
class LanguageFilterViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val preferences = SourcePreferences(InMemoryPreferenceStore(), deviceLanguage = "en")

    private suspend fun TestScope.viewModel(sources: Boolean): LanguageFilterViewModel {
        val extensions = ExtensionsFixture(SITES, folder.root, StandardTestDispatcher(testScheduler))
        val registry = extensions.registry(preferences.addedExtensions, backgroundScope)

        extensions.index.current()
        SITES.forEach { preferences.addedExtensions += it.key }
        runCurrent()

        return LanguageFilterViewModel(SourceListRepository(registry, preferences),
            extensions.list(preferences, backgroundScope), SavedStateHandle(mapOf("sources" to sources)))
    }

    private fun LanguageFilterViewModel.summary() = uiState.value.groups.map { group ->
        "${group.language}:${group.enabled}" + group.sources.joinToString("") { " ${it.source.name}=${it.enabled}" }
    }

    @Test
    fun theEnabledLanguageMovesAheadOfTheOthersWithoutReopeningTheFilter() = runTest {
        val model = viewModel(sources = true)

        runCurrent()
        model.onAction(LanguageFilterAction.ToggleLanguage("fr"))
        model.onAction(LanguageFilterAction.ToggleLanguage("en"))
        runCurrent()

        assertEquals(listOf("fr:true Lumière=true", "en:false"), model.summary())
    }

    @Test
    fun anEnabledLanguageListsItsSourcesAndAHiddenOneShowsUnchecked() = runTest {
        val model = viewModel(sources = true)

        runCurrent()

        val zeta = model.uiState.value.groups.first().sources.first { it.source.name == "Zeta" }.source.id

        model.onAction(LanguageFilterAction.ToggleSource(zeta))
        model.onAction(LanguageFilterAction.ToggleLanguage("fr"))
        runCurrent()

        assertEquals(listOf("en:true Alpha=true Zeta=false", "fr:true Lumière=true"), model.summary())
    }

    @Test
    fun aSourceOfAContentTheMemberDoesNotAllowIsNotThereToTick() = runTest {
        preferences.hiddenRatings += ContentRating.MIXED

        val model = viewModel(sources = true)

        runCurrent()
        model.onAction(LanguageFilterAction.ToggleLanguage("fr"))
        runCurrent()

        assertEquals(listOf("en:true Alpha=true Zeta=true"), model.summary())
    }

    @Test
    fun theExtensionsModeListsTheLanguagesOfTheIndexOnly() = runTest {
        val model = viewModel(sources = false)

        runCurrent()

        assertEquals(listOf("en:true", "fr:false"), model.summary())
        assertEquals(false, model.uiState.value.sources)
    }
}
