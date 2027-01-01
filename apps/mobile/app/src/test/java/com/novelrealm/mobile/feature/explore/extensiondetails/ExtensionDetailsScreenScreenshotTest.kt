package com.novelrealm.mobile.feature.explore.extensiondetails

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import android.content.Context
import androidx.lifecycle.SavedStateHandle
import com.novelrealm.mobile.core.data.sitenetwork.SiteBrowsingStore
import com.novelrealm.mobile.core.data.source.ExtensionsFixture
import com.novelrealm.mobile.core.data.source.TestSite
import com.novelrealm.mobile.core.data.source.definition.ContentRating
import com.novelrealm.mobile.core.data.source.registry.SourceRegistry
import com.novelrealm.mobile.core.data.source.sources.SourceListRepository
import com.novelrealm.mobile.core.preference.settings.SourcePreferences
import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
import com.novelrealm.mobile.core.preference.store.plusAssign
import com.novelrealm.mobile.core.sitenetwork.sites.SiteNetwork
import com.novelrealm.mobile.core.sitenetwork.sites.SiteNetworkConfig
import com.novelrealm.mobile.core.sitenetwork.sites.SiteUserAgent
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private val SITES = listOf(
    TestSite("lumiere", "Lumière Nocturne", "fr", adult = true),
    TestSite("tidewater", "Tidewater Tales", logo = "tidewater"),
)

/** Mihon's details of an extension: its header, its removal, and the switch of its source. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class ExtensionDetailsScreenScreenshotTest {
    @get:Rule val screenshots = ScreenshotRule()
    @get:Rule val folder = TemporaryFolder()

    private val sites = UnconfinedTestDispatcher()
    private val preferences = SourcePreferences(InMemoryPreferenceStore(), deviceLanguage = "fr")

    private fun provide(key: String): SourceRegistry {
        val extensions = ExtensionsFixture(SITES, folder.root, sites)
        val registry = extensions.registry(preferences.addedExtensions, CoroutineScope(sites))

        runBlocking { extensions.index.current() }
        SITES.forEach { preferences.addedExtensions += it.key }

        screenshots.provide(ExtensionDetailsViewModel::class.java, ExtensionDetailsViewModel(
            SavedStateHandle(mapOf("key" to key)), extensions.list(preferences, CoroutineScope(sites)),
            SourceListRepository(registry, preferences), browsing()))

        return registry
    }

    private fun browsing(): SiteBrowsingStore {
        val context: Context = RuntimeEnvironment.getApplication()
        val network = SiteNetwork(SiteNetworkConfig(context, File(context.cacheDir, "sites"), null,
            SiteUserAgent({ 150 })))

        return SiteBrowsingStore(context, network, sites, sites)
    }

    @Test
    fun theSwitchHidesTheSourceAndRemoveTakesTheSiteOutAndCloses() {
        val registry = provide("lumiere")
        var closed = false

        screenshots.capture("extension-details", { screenshots.compose.onAllNodes(hasText("Lumière Nocturne"))
            .fetchSemanticsNodes().isNotEmpty() }) {
            ExtensionDetailsScreen(ExtensionDetailsNavigation({ closed = true }, { _, _ -> }))
        }

        val lumiere = runBlocking { registry.getCatalogueSources() }.first { it.name == "Lumière Nocturne" }.id

        screenshots.compose.onNode(hasText("Français") and isToggleable()).performClick()
        screenshots.compose.waitForIdle()

        val hidden = preferences.disabledSources.get()

        screenshots.compose.onNodeWithText("Retirer").performClick()
        screenshots.compose.waitUntil { closed }

        assertEquals(setOf(lumiere.toString()), hidden)
        assertEquals(setOf("tidewater"), preferences.addedExtensions.get())
    }

    @Test
    fun aFilteredExtensionSaysWhatItHoldsAndWhichBoxToTick() {
        preferences.hiddenRatings += ContentRating.MIXED
        provide("lumiere")

        screenshots.capture("extension-details-filtered", {
            screenshots.compose.onAllNodes(hasText("Lumière Nocturne")).fetchSemanticsNodes().isNotEmpty()
        }) {
            ExtensionDetailsScreen(ExtensionDetailsNavigation({}, { _, _ -> }))
        }

        screenshots.compose.onNode(hasText("peut contenir des romans 18+", substring = true)
            and hasText("cochez «\u00a0Mixte\u00a0»", substring = true)).assertExists()
    }

    @Test
    fun anOrphanedSiteWarnsThatItLeftTheIndex() {
        preferences.rememberExtension("brumes", "Brumes et Lanternes", "fr")
        preferences.addedExtensions += "brumes"
        provide("brumes")

        screenshots.capture("extension-details-orphaned", {
            screenshots.compose.onAllNodes(hasText("Brumes et Lanternes")).fetchSemanticsNodes().isNotEmpty()
        }) {
            ExtensionDetailsScreen(ExtensionDetailsNavigation({}, { _, _ -> }))
        }
    }
}
