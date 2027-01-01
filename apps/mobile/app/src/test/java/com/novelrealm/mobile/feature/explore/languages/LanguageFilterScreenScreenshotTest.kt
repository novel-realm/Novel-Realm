package com.novelrealm.mobile.feature.explore.languages

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.SavedStateHandle
import com.novelrealm.mobile.core.data.extension.PhoneOfExtensions
import com.novelrealm.mobile.core.data.source.ExtensionsFixture
import com.novelrealm.mobile.core.data.source.SiteStub
import com.novelrealm.mobile.core.data.source.TestSite
import com.novelrealm.mobile.core.data.source.sources.SourceListRepository
import com.novelrealm.mobile.core.preference.settings.SourcePreferences
import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
import com.novelrealm.mobile.core.preference.store.plusAssign
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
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

private val SITES = listOf(
    TestSite("brumes", "Brumes et Lanternes", "fr"),
    TestSite("lumiere", "Lumière Nocturne", "fr"),
    TestSite("tidewater", "Tidewater Tales"),
    TestSite("sakura", "Sakura Shosetsu", "ja"),
)

/** The languages of the Sources tab: a switch per language, and under an enabled one a box per source. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class LanguageFilterScreenScreenshotTest {
    @get:Rule val screenshots = ScreenshotRule()
    @get:Rule val folder = TemporaryFolder()

    private val sites = UnconfinedTestDispatcher()

    @Test
    fun anEnabledLanguageListsItsSourcesAndAHiddenOneIsUnchecked() {
        val preferences = SourcePreferences(InMemoryPreferenceStore(), deviceLanguage = "fr")
        val extensions = ExtensionsFixture(SITES, folder.root, sites)
        val registry = extensions.registry(preferences.addedExtensions, CoroutineScope(sites))

        runBlocking { extensions.index.current() }
        SITES.forEach { preferences.addedExtensions += it.key }

        val lumiere = runBlocking { registry.getCatalogueSources() }.first { it.name == "Lumière Nocturne" }

        preferences.disabledSources += lumiere.id.toString()

        val repositories = PhoneOfExtensions(folder.root, CoroutineScope(sites), sites, SiteStub { null })
        val model = LanguageFilterViewModel(SourceListRepository(registry, preferences),
            extensions.list(preferences, repositories), repositories.store,
            SavedStateHandle(mapOf("sources" to true)))

        screenshots.provide(LanguageFilterViewModel::class.java, model)
        screenshots.capture("language-filter", { screenshots.compose.onAllNodes(hasText("Lumière Nocturne"))
            .fetchSemanticsNodes().isNotEmpty() }) {
            LanguageFilterScreen(LanguageFilterNavigation({}))
        }

        screenshots.compose.onNodeWithText("日本語").assertIsDisplayed()
    }
}
