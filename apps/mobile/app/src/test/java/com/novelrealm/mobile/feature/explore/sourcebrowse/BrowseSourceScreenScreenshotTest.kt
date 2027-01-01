package com.novelrealm.mobile.feature.explore.sourcebrowse

import androidx.compose.ui.test.hasText
import androidx.lifecycle.SavedStateHandle
import com.novelrealm.mobile.core.data.novel.NovelUpdate
import com.novelrealm.mobile.core.data.source.ExtensionsFixture
import com.novelrealm.mobile.core.data.source.TestSite
import com.novelrealm.mobile.core.data.source.browse.BrowseFavoriteRepository
import com.novelrealm.mobile.core.data.source.browse.BrowseRowsFixture
import com.novelrealm.mobile.core.data.source.browse.BrowsedSites
import com.novelrealm.mobile.core.data.source.browse.SourceBrowseRepository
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
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The browse of a source: its popular novels in the compact grid, under the listings and the filter, a novel of the
 * library dimmed under its badge; and the stub of a source whose extension is gone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class BrowseSourceScreenScreenshotTest {
    @get:Rule val screenshots = ScreenshotRule()
    @get:Rule val folder = TemporaryFolder()

    private val sites = UnconfinedTestDispatcher()

    @Test
    fun thePopularNovelsOfTheSourceFillTheGrid() {
        val preferences = SourcePreferences(InMemoryPreferenceStore(), deviceLanguage = "fr")
        val extensions = ExtensionsFixture(listOf(TestSite("lumiere", "Lumière Nocturne", "fr")), folder.root,
            sites)
        val registry = extensions.registry(preferences.addedExtensions, CoroutineScope(sites))

        runBlocking { extensions.index.current() }
        preferences.addedExtensions += "lumiere"

        val sourceId = registry.sources.value.keys.single()
        val rows = runBlocking { BrowseRowsFixture(DatabaseFixture.open(), folder.newFolder("covers")) }

        // A novel of the page joined the library before: its row is found again, and shows the badge.
        runBlocking {
            val kept = rows.browsed.networkToLocalNovel(networkNovel("A Quiet River", sourceId,
                "/novels/a-quiet-river").copy(thumbnailUrl = "https://alpha.example.org/river.jpg"))

            rows.novels.update(NovelUpdate(kept.id) { favoriteAt = Instant.fromEpochMilliseconds(1) })
        }

        val repository = SourceBrowseRepository(BrowsedSites(registry, extensions.index, preferences), rows.browsed,
            sites)
        val route = SavedStateHandle(mapOf("sourceId" to sourceId))

        screenshots.provide(BrowseSourceViewModel::class.java, BrowseSourceViewModel(repository,
            BrowseFavoriteRepository(rows.favorites, sites), preferences, LibraryPreferences(InMemoryPreferenceStore()),
            route))

        screenshots.capture("browse-source", { screenshots.compose.onAllNodes(hasText("A Quiet River"))
            .fetchSemanticsNodes().isNotEmpty() }) {
            BrowseSourceScreen(BrowseSourceNavigation({}, {}, { _, _ -> }))
        }
    }

    @Test
    fun aSourceWhoseExtensionIsGoneShowsTheNameThePhoneStored() {
        val preferences = SourcePreferences(InMemoryPreferenceStore(), deviceLanguage = "fr")
        val extensions = ExtensionsFixture(emptyList(), folder.root, sites)
        val registry = extensions.registry(preferences.addedExtensions, CoroutineScope(sites))
        val rows = runBlocking { BrowseRowsFixture(DatabaseFixture.open(), folder.newFolder("covers")) }
        val gone = SiteDefinition(schema = 1, revision = 1, minAppEngine = 1, key = "lumiere",
            name = "Lumière Nocturne", language = "fr", baseUrl = "https://lumiere.example.org", kotlin = "Lumiere")

        runBlocking { rows.sources.store(ExtensionCatalog.EMPTY.copy(revision = 1, sites = listOf(gone)).rows()) }

        val repository = SourceBrowseRepository(BrowsedSites(registry, extensions.index, preferences), rows.browsed,
            sites)

        runBlocking { extensions.index.current() }
        screenshots.provide(BrowseSourceViewModel::class.java, BrowseSourceViewModel(repository,
            BrowseFavoriteRepository(rows.favorites, sites), preferences, LibraryPreferences(InMemoryPreferenceStore()),
            SavedStateHandle(mapOf("sourceId" to HttpSource.generateId("lumiere")))))

        screenshots.capture("browse-source-missing", { screenshots.compose
            .onAllNodes(hasText("Lumière Nocturne (FR)", substring = true)).fetchSemanticsNodes().isNotEmpty() }) {
            BrowseSourceScreen(BrowseSourceNavigation({}, {}, { _, _ -> }))
        }
    }
}
