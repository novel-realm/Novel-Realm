package com.novelrealm.mobile.feature.explore.extensions

import com.novelrealm.mobile.core.data.extension.PhoneOfExtensions
import com.novelrealm.mobile.core.data.extension.repos.RepositoryLink
import com.novelrealm.mobile.core.data.source.ExtensionsFixture
import com.novelrealm.mobile.core.data.source.SiteAnswer
import com.novelrealm.mobile.core.data.source.SiteStub
import com.novelrealm.mobile.core.data.source.TestSite
import com.novelrealm.mobile.core.preference.settings.SourcePreferences
import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
import com.novelrealm.mobile.core.preference.store.minusAssign
import com.novelrealm.mobile.testing.MainDispatcherRule
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val LINK = "https://raw.githubusercontent.com/lnreader/lnreader-plugins/v3/list"

private val SITES = listOf(TestSite("alpha", "Alpha"), TestSite("zeta", "Zeta"))

class ExtensionsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val preferences = SourcePreferences(InMemoryPreferenceStore(), deviceLanguage = "en")

    private fun TestScope.viewModel(): ExtensionsViewModel {
        val extensions = ExtensionsFixture(SITES, folder.root, StandardTestDispatcher(testScheduler))

        return ExtensionsViewModel(extensions.list(preferences, backgroundScope))
    }

    private fun ExtensionsViewModel.rows() = uiState.value.items.map {
        when (it) {
            ExtensionListItem.UpdatesHeader -> "# updates"
            ExtensionListItem.AddedHeader -> "# added"
            is ExtensionListItem.LanguageHeader -> "# ${it.language}"
            is ExtensionListItem.Item -> it.extension.name
        }
    }

    @Test
    fun theOpeningRefreshReadsTheIndexAndEndsEvenOffline() = runTest {
        val model = viewModel()

        model.refreshed()

        assertFalse(model.uiState.value.isRefreshing)
        assertEquals(listOf("# en", "Alpha", "Zeta"), model.rows())
    }

    @Test
    fun anAddedSiteMovesUnderTheAddedHeaderAndBackWhenRemoved() = runTest {
        val model = viewModel()

        model.refreshed()
        model.onAction(ExtensionsAction.Add("zeta"))
        runCurrent()

        val added = model.rows()

        preferences.addedExtensions -= "zeta"
        runCurrent()

        assertEquals(listOf("# added", "Zeta", "# en", "Alpha"), added)
        assertEquals(emptySet<String>(), preferences.addedExtensions.get())
        assertEquals(listOf("# en", "Alpha", "Zeta"), model.rows())
    }

    @Test
    fun theLongPressOfAnAddedSiteRemovesItAtOnce() = runTest {
        val model = viewModel()

        model.refreshed()
        model.onAction(ExtensionsAction.Add("zeta"))
        runCurrent()
        model.onAction(ExtensionsAction.Remove("zeta"))
        runCurrent()

        assertEquals(emptySet<String>(), preferences.addedExtensions.get())
        assertEquals(listOf("# en", "Alpha", "Zeta"), model.rows())
    }

    @Test
    fun theSearchFiltersTheSites() = runTest {
        val model = viewModel()

        model.refreshed()
        model.onAction(ExtensionsAction.Search("zet"))
        runCurrent()

        assertEquals("zet", model.uiState.value.searchQuery)
        assertEquals(listOf("# en", "Zeta"), model.rows())
    }

    @Test
    fun updateAllUpdatesEveryExtensionTheSearchShows() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val phone = PhoneOfExtensions(folder.root, backgroundScope, dispatcher, SiteStub { request ->
            SiteAnswer(if (request.url.host == "files.test") "code" else list)
        })

        phone.store.add(phone.store.find(LINK) as RepositoryLink.Found)
        phone.install("lnreader:delta", "lnreader:deep", "lnreader:moon")
        list = list.replace("1.0.0", "2.0.0")

        val model = ExtensionsViewModel(ExtensionsFixture(SITES, folder.root, dispatcher).list(preferences, phone))

        model.refreshed()
        model.onAction(ExtensionsAction.Search("de"))
        runCurrent()
        assertEquals(3, model.uiState.value.updates)
        model.onAction(ExtensionsAction.UpdateAll)
        runCurrent()
        model.onAction(ExtensionsAction.Search(null))
        phone.manager.steps.first { it.isEmpty() }
        runCurrent()

        assertEquals(listOf("# updates", "Moon", "# added", "Deep", "Delta", "# en", "Alpha", "Zeta"), model.rows())
    }

    private var list = "delta Delta en 1.0.0\ndeep Deep en 1.0.0\nmoon Moon en 1.0.0"
}

/** The state once the refresh of the index ended, on the threads of OkHttp. */
private suspend fun ExtensionsViewModel.refreshed() = uiState.first { !it.isLoading && !it.isRefreshing }
