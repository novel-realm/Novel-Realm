package com.novelrealm.mobile.feature.explore.globalsearch

import androidx.lifecycle.SavedStateHandle
import com.novelrealm.mobile.core.data.novel.NovelUpdate
import com.novelrealm.mobile.core.data.source.ExtensionsFixture
import com.novelrealm.mobile.core.data.source.SiteAnswer
import com.novelrealm.mobile.core.data.source.SiteStub
import com.novelrealm.mobile.core.data.source.TestSite
import com.novelrealm.mobile.core.data.source.browse.BrowseRowsFixture
import com.novelrealm.mobile.core.data.source.globalsearch.GlobalSearchRepository
import com.novelrealm.mobile.core.data.source.recorded
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.preference.settings.SourcePreferences
import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
import com.novelrealm.mobile.core.preference.store.plusAssign
import com.novelrealm.mobile.core.sitenetwork.checks.CheckStep
import com.novelrealm.mobile.core.sitenetwork.checks.SiteCheck
import com.novelrealm.mobile.core.sitenetwork.checks.SiteChecks
import com.novelrealm.mobile.core.sitenetwork.sites.SiteNetwork
import com.novelrealm.mobile.core.sitenetwork.sites.SiteNetworkConfig
import com.novelrealm.mobile.core.sitenetwork.sites.SiteUserAgent
import com.novelrealm.mobile.feature.explore.sourcesearch.SearchItemResult
import com.novelrealm.mobile.feature.explore.sourcesearch.SourceSearch
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.ScreenshotApplication
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private val SITES = listOf(TestSite("alpha", "Alpha"), TestSite("zeta", "Zeta"))
private const val GENRES = "/api/genres"

private class RefusedCheck(override val needsMember: Boolean) : CheckStep {
    val asked = CompletableDeferred<SiteCheck>()

    override suspend fun pass(check: SiteCheck): Boolean {
        asked.complete(check)

        return false
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], application = ScreenshotApplication::class)
class GlobalSearchViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val preferences = SourcePreferences(InMemoryPreferenceStore(), deviceLanguage = "en")
    private lateinit var extensions: ExtensionsFixture
    private lateinit var repository: GlobalSearchRepository
    private lateinit var rows: BrowseRowsFixture

    private suspend fun TestScope.viewModel(query: String, client: OkHttpClient? = null): GlobalSearchViewModel {
        extensions = ExtensionsFixture(SITES, folder.root, StandardTestDispatcher(testScheduler))

        val registry = extensions.registry(preferences.addedExtensions, backgroundScope,
            client ?: extensions.site.client)

        rows = BrowseRowsFixture(DatabaseFixture.open(), folder.newFolder("covers"))
        repository = GlobalSearchRepository(registry, preferences, rows.browsed, StandardTestDispatcher(testScheduler))

        extensions.index.current()
        SITES.forEach { preferences.addedExtensions += it.key }
        runCurrent()
        preferences.pinnedSources += registry.getCatalogueSources().first { it.name == "Zeta" }.id.toString()

        return GlobalSearchViewModel(repository, SavedStateHandle(mapOf("query" to query)))
    }

    private fun GlobalSearchViewModel.results() = uiState.value.items.map { search ->
        val result = search.result as SearchItemResult.Success

        search.source.name to result.novels.size
    }

    private fun searches() = extensions.site.requests.count { it.url.encodedPath == "/api/series" }

    @Test
    fun aBuiltInSourceWithNoCachedGenresCanReturnResultsWithoutOpeningACheckForItsFilters() = runTest {
        val hidden = RefusedCheck(needsMember = false)
        val member = RefusedCheck(needsMember = true)
        val checks = SiteChecks(listOf(hidden, member), backgroundScope)
        val network = SiteNetwork(SiteNetworkConfig(RuntimeEnvironment.getApplication(), folder.newFolder("http"),
            null, SiteUserAgent({ null })))
        val site = SiteStub { request ->
            if (request.url.encodedPath == GENRES) {
                SiteAnswer("", headers = mapOf("cf-mitigated" to "challenge", "Server" to "cloudflare"))
            } else {
                SiteAnswer(recorded("chikari/series.json"))
            }
        }

        val client = network.sourceClient(checks).newBuilder().addInterceptor(site).build()
        val model = viewModel("heavens", client)

        model.answered()
        assertEquals(GENRES, hidden.asked.await().url.encodedPath)
        runCurrent()

        assertFalse(member.asked.isCompleted)
        assertEquals(listOf("Zeta" to 2), model.results())
        client.cache?.close()
    }

    @Test
    fun theQueryOfTheRouteSearchesThePinnedSources() = runTest {
        val model = viewModel("heavens")

        model.answered()

        assertEquals(listOf("Zeta" to 2), model.results())
        assertEquals(1 to 1, model.uiState.value.progress to model.uiState.value.total)
    }

    // The library opens the search with a query, which Android gives back once it killed the app in the background.
    @Test
    fun aSearchReopenedBeforeTheIndexIsReadSearchesTheSourcesAdded() = runTest {
        val pinned = viewModel("heavens").also { it.answered() }.uiState.value.items.single().source.id
        val reopened = ExtensionsFixture(SITES, folder.newFolder("reopened"), StandardTestDispatcher(testScheduler))
        val registry = reopened.registry(preferences.addedExtensions, backgroundScope)
        val model = GlobalSearchViewModel(GlobalSearchRepository(registry, preferences, rows.browsed,
            StandardTestDispatcher(testScheduler)), SavedStateHandle(mapOf("query" to "heavens")))

        model.answered()

        assertEquals(listOf(pinned), model.uiState.value.items.map { it.source.id })
    }

    @Test
    fun aSearchWithoutAnyExtensionIsNotOneWithoutAPinnedSource() = runTest {
        val model = viewModel("heavens")

        model.answered()
        preferences.pinnedSources.set(emptySet())
        model.onAction(GlobalSearchAction.ChangeQuery("river"))
        model.onAction(GlobalSearchAction.Search)
        runCurrent()

        val unpinned = model.uiState.value

        preferences.addedExtensions.set(emptySet())
        runCurrent()
        model.onAction(GlobalSearchAction.ChangeQuery("lake"))
        model.onAction(GlobalSearchAction.Search)
        runCurrent()

        val none = model.uiState.value

        assertEquals(listOf(true to true, true to false),
            listOf(unpinned, none).map { it.noSources to it.anyAdded })
    }

    @Test
    fun aFirstSearchShowsThePinnedSourcesWithOrWithoutResultsAsMihon() = runTest {
        val model = viewModel("heavens")

        runCurrent()

        assertTrue(model.uiState.value.pinnedOnly)
        assertFalse(model.uiState.value.onlyShowHasResults)
    }

    @Test
    fun widerSourcesForTheSameQueryAskOnlyTheSourcesNotAskedYet() = runTest {
        val model = viewModel("heavens")

        model.answered()
        model.onAction(GlobalSearchAction.SetPinnedOnly(false))
        model.answered()

        assertEquals(listOf("Zeta" to 2, "Alpha" to 2), model.results())
        assertEquals(2, searches())
    }

    @Test
    fun aNewQueryAsksEverySourceAgainAndTheSameOneAsksNothing() = runTest {
        val model = viewModel("heavens")

        model.answered()
        model.onAction(GlobalSearchAction.Search)

        val unchanged = searches()

        model.onAction(GlobalSearchAction.ChangeQuery("river"))
        model.onAction(GlobalSearchAction.Search)
        model.answered()

        val last = extensions.site.requests.last { it.url.encodedPath == "/api/series" }

        assertEquals(1, unchanged)
        assertEquals(2, searches())
        assertEquals("river", last.url.queryParameter("q"))
    }

    @Test
    fun anEmptyQueryWaitsForTheMember() = runTest {
        val model = viewModel("")

        runCurrent()

        assertEquals(emptyList<SourceSearch>(), model.uiState.value.items)
        assertEquals(0, searches())
    }

    @Test
    fun aQueryTypedButNotSearchedYetSaysNothingOfTheSources() = runTest {
        val model = viewModel("")

        model.onAction(GlobalSearchAction.ChangeQuery("h"))
        runCurrent()

        assertFalse(model.uiState.value.noSources)
        assertNull(model.uiState.value.searchedQuery)
    }

    @Test
    fun theFilterOfTheSourcesWithResultsIsKeptForTheNextSearch() = runTest {
        val model = viewModel("heavens")

        runCurrent()
        model.onAction(GlobalSearchAction.ToggleHasResults)
        runCurrent()

        val next = GlobalSearchViewModel(repository, SavedStateHandle(mapOf("query" to "river")))

        runCurrent()

        assertTrue(model.uiState.value.onlyShowHasResults)
        assertTrue(next.uiState.value.onlyShowHasResults)
        assertTrue(preferences.globalSearchFilterState.get())
    }

    @Test
    fun aResultIsDrawnFromItsRowSoThatItShowsTheLibrary() = runTest {
        val model = viewModel("heavens")

        model.answered()

        val row = (model.uiState.value.items.single().result as SearchItemResult.Success).novels.first()
        val listed = row.value

        rows.novels.update(NovelUpdate(listed.id) { favoriteAt = Instant.fromEpochMilliseconds(1) })

        assertFalse(listed.favorite)
        assertTrue(row.first { it.favorite }.id == listed.id)
    }
}

/** The state once every source answered, on the threads of OkHttp. */
private suspend fun GlobalSearchViewModel.answered() = uiState.first { it.total > 0 && it.progress == it.total }
