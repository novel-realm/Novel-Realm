package com.novelrealm.mobile.feature.explore.catalog

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.extension.ListedExtensions
import com.novelrealm.mobile.core.data.extension.PhoneOfExtensions
import com.novelrealm.mobile.core.data.extension.addLnReader
import com.novelrealm.mobile.core.data.extension.phoneWithoutRepository
import com.novelrealm.mobile.core.data.novel.LibraryRepository
import com.novelrealm.mobile.core.data.source.ExtensionsFixture
import com.novelrealm.mobile.core.data.source.TestSite
import com.novelrealm.mobile.core.data.source.index.AppEngine
import com.novelrealm.mobile.core.data.source.registry.SourceRegistry
import com.novelrealm.mobile.core.data.source.sources.SourceListRepository
import com.novelrealm.mobile.core.data.sourcedb.GetSourcesWithFavoriteCount
import com.novelrealm.mobile.core.data.sourcedb.SetMigrateSorting
import com.novelrealm.mobile.core.data.sourcedb.SourceRepository
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.preference.settings.SourcePreferences
import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
import com.novelrealm.mobile.core.preference.store.plusAssign
import com.novelrealm.mobile.feature.explore.extensions.ExtensionsViewModel
import com.novelrealm.mobile.feature.explore.migratesources.MigrateSourcesViewModel
import com.novelrealm.mobile.feature.explore.sources.SourcesViewModel
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private val SITES = listOf(
    TestSite("brumes", "Brumes et Lanternes", "fr"),
    TestSite("lumiere", "Lumière Nocturne", "fr", adult = true),
    TestSite("tidewater", "Tidewater Tales", logo = "tidewater"),
    TestSite("polyglot", "Polyglotte", "all"),
    TestSite("sakura", "Sakura Shosetsu", "ja"),
    TestSite("future", "Future Engine", "fr", minAppEngine = AppEngine.VERSION + 1, logo = "future"),
    TestSite("aube", "Aube Fantastique", "fr"),
)

/**
 * Explorer as Mihon's Browse: the sources of the added extensions, then the extensions of the index, an added one with
 * Mihon's settings button, which opens its details, and another with its WebView and its install button.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class ExploreScreenScreenshotTest {
    @get:Rule val screenshots = ScreenshotRule()
    @get:Rule val folder = TemporaryFolder()

    private val sites = UnconfinedTestDispatcher()

    private val details = mutableListOf<String>()

    private val navigation = ExploreNavigation({ _, _ -> }, {}, {}, { _, _ -> }, onExtensionDetails = { details += it })

    private fun provideModels(phone: PhoneOfExtensions = phoneWithoutRepository(folder.root, CoroutineScope(sites))) {
        val preferences = SourcePreferences(InMemoryPreferenceStore(), deviceLanguage = "fr")
        val extensions = ExtensionsFixture(SITES, folder.root, sites)
        val registry = extensions.registry(preferences.addedExtensions, CoroutineScope(sites))

        runBlocking { extensions.index.current() }
        listOf("brumes", "lumiere", "tidewater", "polyglot").forEach { preferences.addedExtensions += it }

        val pinned = runBlocking { registry.getCatalogueSources() }.first { it.name == "Tidewater Tales" }

        preferences.pinnedSources += pinned.id.toString()

        screenshots.provide(SourcesViewModel::class.java, SourcesViewModel(SourceListRepository(registry, preferences)))
        screenshots.provide(ExtensionsViewModel::class.java,
            ExtensionsViewModel(extensions.list(preferences, phone)))
        screenshots.provide(MigrateSourcesViewModel::class.java, migrateModel(preferences, registry))
    }

    @Test
    fun theExtensionsTabCountsUpdatesAndDropsItsBadgeAfterTheLastOne() {
        val listed = ListedExtensions("moon Moon en 1.0.0")
        val phone = listed.phone(folder.root, CoroutineScope(sites), sites)

        runBlocking {
            phone.addLnReader()
            phone.install("lnreader:moon")
            listed.list = "moon Moon en 2.0.0"
            phone.store.refresh()
        }

        provideModels(phone)
        screenshots.show { ExploreScreen(navigation) }

        val tab = screenshots.compose.onNode(hasText("Extensions") and hasText("1"))

        tab.assertExists()
        runBlocking { phone.install("lnreader:moon") }
        tab.assertDoesNotExist()
    }

    @Test
    fun theRowNamesItsRepositoryEvenWhenItIsTheOnlyOne() {
        val phone = ListedExtensions("moon Moon en 1.0.0").phone(folder.root, CoroutineScope(sites), sites)

        runBlocking {
            phone.addLnReader()
            phone.install("lnreader:moon")
        }

        provideModels(phone)
        screenshots.show { ExploreScreen(navigation) }
        screenshots.compose.onNodeWithText("Extensions").performClick()

        screenshots.compose.onNode(hasText("Moon") and hasText("LNReader", substring = true)).assertExists()
    }

    @Test
    fun aNotificationOfTheUpdatesTurnsToTheExtensionsOnce() {
        val asked = mutableStateOf(false)

        provideModels()
        screenshots.show {
            ExploreScreen(navigation.copy(extensions = asked.value, onExtensions = { asked.value = false }))
        }

        val tab = screenshots.compose.onNodeWithText("Extensions").assertIsNotSelected()

        asked.value = true

        tab.assertIsSelected()
        assertFalse(asked.value)
    }

    @Test
    fun theSourcesGroupThePinnedOnesAboveTheLanguagesAndTheExtensionsListTheIndex() {
        provideModels()

        screenshots.capture("explore-sources", { screenshots.compose.onAllNodes(hasText("Tidewater Tales"))
            .fetchSemanticsNodes().isNotEmpty() }) { ExploreScreen(navigation) }

        screenshots.compose.onNodeWithText("Extensions").performClick()
        screenshots.compose.waitUntil { screenshots.compose.onAllNodes(hasText("Future Engine"))
            .fetchSemanticsNodes().isNotEmpty() }
        screenshots.record("explore-extensions")
        screenshots.compose.onAllNodesWithContentDescription("Paramètres")[0].performClick()

        assertEquals(listOf("brumes"), details)
    }

    @Test
    fun theMenuOfTheExtensionsHoldsTheirFilterAboveTheirRepositories() {
        val opened = mutableListOf<String>()
        val filter = screenshots.compose.activity.getString(R.string.common_filter_label)
        val repositories = screenshots.compose.activity.getString(R.string.explore_repositories_title)
        val menu = screenshots.compose.activity.getString(R.string.common_more_options_description)

        provideModels()
        screenshots.show {
            ExploreScreen(navigation.copy(onLanguages = { sources -> opened += "filter of the sources: $sources" },
                onRepositories = { opened += "repositories" }))
        }

        screenshots.compose.onNodeWithText("Extensions").performClick()
        screenshots.compose.onNodeWithContentDescription(filter).assertDoesNotExist()

        listOf(filter, repositories).forEach { item ->
            screenshots.compose.onNodeWithContentDescription(menu).performClick()
            screenshots.compose.onNodeWithText(item).performClick()
        }

        assertEquals(listOf("filter of the sources: false", "repositories"), opened)
    }

    // The Migrate tab beside the Extensions one is composed with it, on an empty library
    private fun migrateModel(preferences: SourcePreferences, registry: SourceRegistry): MigrateSourcesViewModel {
        val handler = runBlocking { DatabaseFixture.open() }.handler

        return MigrateSourcesViewModel(GetSourcesWithFavoriteCount(LibraryRepository(handler),
            SourceRepository(handler), preferences), SetMigrateSorting(preferences), preferences, registry)
    }
}
