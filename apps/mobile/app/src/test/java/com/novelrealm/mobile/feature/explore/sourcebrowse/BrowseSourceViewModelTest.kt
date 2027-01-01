package com.novelrealm.mobile.feature.explore.sourcebrowse

import androidx.lifecycle.SavedStateHandle
import androidx.paging.PagingDataEvent
import androidx.paging.PagingDataPresenter
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novel.NovelUpdate
import com.novelrealm.mobile.core.data.source.ExtensionsFixture
import com.novelrealm.mobile.core.data.source.SiteAnswer
import com.novelrealm.mobile.core.data.source.SiteStub
import com.novelrealm.mobile.core.data.source.TestSite
import com.novelrealm.mobile.core.data.source.browse.BrowseFavoriteRepository
import com.novelrealm.mobile.core.data.source.browse.BrowseRowsFixture
import com.novelrealm.mobile.core.data.source.browse.BrowsedSites
import com.novelrealm.mobile.core.data.source.browse.SourceBrowseRepository
import com.novelrealm.mobile.core.data.source.browse.SourceListing
import com.novelrealm.mobile.core.data.source.definition.SiteDefinition
import com.novelrealm.mobile.core.data.source.index.ExtensionCatalog
import com.novelrealm.mobile.core.data.source.online.HttpSource
import com.novelrealm.mobile.core.data.source.registry.rows
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.database.networkNovel
import com.novelrealm.mobile.core.preference.library.LibraryPreferences
import com.novelrealm.mobile.core.preference.settings.SourcePreferences
import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
import com.novelrealm.mobile.core.preference.store.plusAssign
import com.novelrealm.mobile.core.ui.favorite.FavoriteQuestion
import com.novelrealm.mobile.feature.explore.novelgrid.BrowseLayout
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.ScreenshotApplication
import kotlin.time.Instant
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private val SITES = listOf(TestSite("alpha", "Alpha"))

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], application = ScreenshotApplication::class)
class BrowseSourceViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val preferences = SourcePreferences(InMemoryPreferenceStore(), deviceLanguage = "en")
    private lateinit var repository: SourceBrowseRepository
    private lateinit var favorites: BrowseFavoriteRepository
    private lateinit var rows: BrowseRowsFixture
    private lateinit var extensions: ExtensionsFixture

    private suspend fun TestScope.alphaId(site: SiteStub? = null): Long {
        extensions = ExtensionsFixture(SITES, folder.root, StandardTestDispatcher(testScheduler))

        val network = site?.client ?: extensions.site.client
        val registry = extensions.registry(preferences.addedExtensions, backgroundScope, network)

        rows = BrowseRowsFixture(DatabaseFixture.open(), folder.newFolder("covers"))
        repository = SourceBrowseRepository(BrowsedSites(registry, extensions.index, preferences), rows.browsed,
            StandardTestDispatcher(testScheduler))
        favorites = BrowseFavoriteRepository(rows.favorites, StandardTestDispatcher(testScheduler))
        extensions.index.current()
        preferences.addedExtensions += "alpha"
        runCurrent()

        return registry.sources.value.keys.single()
    }

    private fun viewModel(arguments: Map<String, Any>) = BrowseSourceViewModel(repository, favorites, preferences,
        LibraryPreferences(InMemoryPreferenceStore()), SavedStateHandle(arguments))

    @Test
    fun aHiddenFirstPageLeadsToTheNextAndAddingItsLastNovelEmptiesTheGrid() = runTest {
        val site = SiteStub { request ->
            if (request.url.encodedPath == "/api/genres") return@SiteStub SiteAnswer("[]")

            val slug = if (request.url.queryParameter("offset") == "0") "kept" else "new"

            SiteAnswer("""{"items":[{"slug":"$slug","title":"$slug"}],"total":2}""")
        }

        val id = alphaId(site)
        val kept = rows.browsed.networkToLocalNovel(networkNovel("kept", id, "/novels/kept"))

        rows.novels.update(NovelUpdate(kept.id) { favoriteAt = Instant.fromEpochMilliseconds(1) })
        preferences.hideInLibraryItems.set(true)

        val model = viewModel(mapOf("sourceId" to id))
        val presenter = object : PagingDataPresenter<StateFlow<Novel>>(StandardTestDispatcher(testScheduler)) {
            override suspend fun presentPagingDataEvent(event: PagingDataEvent<StateFlow<Novel>>) = Unit
        }

        runCurrent()
        backgroundScope.launch { model.uiState.value.novels.collectLatest(presenter::collectFrom) }
        presenter.onPagesUpdatedFlow.first { presenter.size > 0 }

        val visible = presenter.snapshot().items.single().value

        assertEquals("/novels/new", visible.url)

        rows.novels.update(NovelUpdate(visible.id) { favoriteAt = Instant.fromEpochMilliseconds(2) })
        runCurrent()

        assertEquals(0, presenter.size)
        assertEquals(2, site.requests.count { it.url.encodedPath == "/api/series" })
    }

    @Test
    fun theLatestNovelsOpenAsAskedAndTheSourceBecomesTheLastUsed() = runTest {
        val id = alphaId()
        val model = viewModel(mapOf("sourceId" to id, "latest" to true))

        runCurrent()

        val state = model.uiState.value

        assertEquals(SourceListing.Latest, state.listing)
        assertEquals(BrowsedSource(id, "Alpha", supportsLatest = true, homeUrl = "https://alpha.example.org"),
            state.source)
        assertEquals(id, preferences.lastUsedSource.get())
    }

    @Test
    fun aSearchFromTheRouteKeepsItsQueryAndClosingItReturnsToThePopularNovels() = runTest {
        val model = viewModel(mapOf("sourceId" to alphaId(), "query" to "heavens"))

        runCurrent()

        val searched = model.uiState.value

        model.onAction(BrowseSourceAction.ChangeQuery(null))

        assertEquals("heavens", (searched.listing as SourceListing.Search).query)
        assertEquals("heavens", searched.toolbarQuery)
        assertEquals(SourceListing.Popular, model.uiState.value.listing)
        assertNull(model.uiState.value.toolbarQuery)
    }

    @Test
    fun aGenreNoFilterOffersIsSearchedAsText() = runTest {
        val model = viewModel(mapOf("sourceId" to alphaId(), "query" to "Fantasy", "genre" to true))

        runCurrent()

        assertEquals("Fantasy", (model.uiState.value.listing as SourceListing.Search).query)
    }

    @Test
    fun applyingTheFiltersKeepsTheQueryAndTheLayoutIsKeptForTheNextBrowse() = runTest {
        val id = alphaId()
        val model = viewModel(mapOf("sourceId" to id))

        runCurrent()
        model.onAction(BrowseSourceAction.Search("river"))
        model.onAction(BrowseSourceAction.ApplyFilters)
        model.onAction(BrowseSourceAction.SetLayout(BrowseLayout.List))
        runCurrent()

        assertEquals("river", (model.uiState.value.listing as SourceListing.Search).query)
        assertEquals(BrowseLayout.List, viewModel(mapOf("sourceId" to id)).uiState.value.layout)
    }

    @Test
    fun aSourceNoLongerAddedIsMissing() = runTest {
        alphaId()

        val model = viewModel(mapOf("sourceId" to 7L))

        advanceUntilIdle()

        assertEquals(MissingSource(null, "7"), model.uiState.value.missing)
    }

    @Test
    fun aSourceWhoseExtensionIsGoneIsTheStubOfItsStoredNameAndLanguage() = runTest {
        alphaId()

        val gone = SiteDefinition(schema = 1, revision = 1, minAppEngine = 1, key = "lumiere", name = "Lumière",
            language = "fr", baseUrl = "https://lumiere.example.org", kotlin = "Lumiere")

        rows.sources.store(ExtensionCatalog.EMPTY.copy(revision = 1, sites = listOf(gone)).rows())

        val model = viewModel(mapOf("sourceId" to HttpSource.generateId("lumiere")))

        advanceUntilIdle()

        assertEquals(MissingSource("Lumière", "Lumière (FR)", extensionKey = "lumiere"), model.uiState.value.missing)
    }

    @Test
    fun addingTheExtensionOfAMissingSourceOpensTheSearchAsked() = runTest {
        val id = alphaId()

        rows.sources.store(extensions.index.catalog.value.rows())
        preferences.addedExtensions.set(emptySet())
        runCurrent()

        val model = viewModel(mapOf("sourceId" to id, "query" to "heavens"))

        runCurrent()

        val missing = checkNotNull(model.uiState.value.missing)

        model.onAction(BrowseSourceAction.AddExtension(checkNotNull(missing.extensionKey)))
        runCurrent()

        assertEquals(MissingSource("Alpha", "Alpha (EN)", "alpha"), missing)
        assertNull(model.uiState.value.missing)
        assertEquals("heavens", (model.uiState.value.listing as SourceListing.Search).query)
    }

    @Test
    fun aLongPressAddsTheNovelAndAsksBeforeRemovingIt() = runTest {
        val model = viewModel(mapOf("sourceId" to alphaId()))
        val listed = rows.browsed.networkToLocalNovel(networkNovel())

        model.onAction(BrowseSourceAction.Hold(listed))
        advanceUntilIdle()

        val added = rows.novels.getNovelById(listed.id)

        model.onAction(BrowseSourceAction.Hold(added))
        advanceUntilIdle()

        assertTrue(added.favorite)
        assertEquals(FavoriteQuestion.Remove(added.id), model.uiState.value.favorite.question)

        model.onAction(BrowseSourceAction.DismissDialog)
        model.onAction(BrowseSourceAction.ConfirmRemoval)
        advanceUntilIdle()

        assertEquals(added.favoriteAt, rows.novels.getNovelById(listed.id).favoriteAt)

        model.onAction(BrowseSourceAction.Hold(added))
        model.onAction(BrowseSourceAction.ConfirmRemoval)
        advanceUntilIdle()

        assertFalse(rows.novels.getNovelById(listed.id).favorite)
        assertNull(model.uiState.value.favorite.question)
        assertEquals(emptyList<String>(), novelRequests())
    }

    @Test
    fun aNovelOfTheSameTitleInTheLibraryAsksBeforeTheNovelIsAdded() = runTest {
        val model = viewModel(mapOf("sourceId" to alphaId()))
        val kept = rows.browsed.networkToLocalNovel(networkNovel("A River", url = "/kept"))
        val listed = rows.browsed.networkToLocalNovel(networkNovel("A River", url = "/listed"))

        model.onAction(BrowseSourceAction.Hold(kept))
        advanceUntilIdle()
        model.onAction(BrowseSourceAction.Hold(listed))
        advanceUntilIdle()

        val question = model.uiState.value.favorite.question as FavoriteQuestion.Duplicates

        assertEquals(listOf(kept.id), question.duplicates.map { it.id })
        assertFalse(rows.novels.getNovelById(listed.id).favorite)

        model.onAction(BrowseSourceAction.DismissDialog)
        model.onAction(BrowseSourceAction.AddDuplicate(question))
        advanceUntilIdle()

        assertNull(model.uiState.value.favorite.question)
        assertTrue(rows.novels.getNovelById(listed.id).favorite)
    }

    /** What the site was asked of a novel: a long press asks it nothing, the genres of its filters aside. */
    private fun novelRequests(): List<String> =
        extensions.site.requests.map { it.url.encodedPath }.filter { it.startsWith("/api/novels") }
}
