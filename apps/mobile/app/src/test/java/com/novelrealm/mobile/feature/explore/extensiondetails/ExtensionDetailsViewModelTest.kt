package com.novelrealm.mobile.feature.explore.extensiondetails

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import com.novelrealm.mobile.core.data.extension.ListedExtensions
import com.novelrealm.mobile.core.data.extension.addLnReader
import com.novelrealm.mobile.core.data.sitenetwork.SiteBrowsingStore
import com.novelrealm.mobile.core.data.source.ExtensionsFixture
import com.novelrealm.mobile.core.data.source.TestSite
import com.novelrealm.mobile.core.data.source.definition.ContentRating
import com.novelrealm.mobile.core.data.source.setting.SourceSetting
import com.novelrealm.mobile.core.data.source.sources.SourceListRepository
import com.novelrealm.mobile.core.preference.settings.SourcePreferences
import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
import com.novelrealm.mobile.core.preference.store.plusAssign
import com.novelrealm.mobile.core.sitenetwork.sites.SiteNetwork
import com.novelrealm.mobile.core.sitenetwork.sites.SiteNetworkConfig
import com.novelrealm.mobile.core.sitenetwork.sites.SiteUserAgent
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.ScreenshotApplication
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private val SITES = listOf(TestSite("alpha", "Alpha", adult = true), TestSite("zeta", "Zeta"))

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], application = ScreenshotApplication::class)
class ExtensionDetailsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val preferences = SourcePreferences(InMemoryPreferenceStore(), deviceLanguage = "en")
    private val context: Context = RuntimeEnvironment.getApplication()
    private val network = SiteNetwork(SiteNetworkConfig(context, File(context.cacheDir, "sites"), null,
        SiteUserAgent({ 150 }))).also { it.cookieJar.removeAll() }

    private lateinit var sources: SourceListRepository

    private suspend fun TestScope.viewModel(key: String = "alpha", load: Boolean = true): ExtensionDetailsViewModel {
        val extensions = ExtensionsFixture(SITES, folder.root, StandardTestDispatcher(testScheduler))
        val registry = extensions.registry(preferences.addedExtensions, backgroundScope)

        SITES.forEach { preferences.addedExtensions += it.key }

        if (load) extensions.index.current()

        runCurrent()
        sources = SourceListRepository(registry, preferences)

        return ExtensionDetailsViewModel(SavedStateHandle(mapOf("key" to key)),
            extensions.list(preferences, backgroundScope), sources,
            SiteBrowsingStore(context, network, mainDispatcherRule.dispatcher, mainDispatcherRule.dispatcher))
    }

    @Test
    fun theDetailsShowTheSiteAndItsSourceEnabled() = runTest {
        val model = viewModel()

        runCurrent()

        val state = model.uiState.value

        assertEquals(false, state.isLoading)
        assertEquals("Alpha" to "1", state.extension?.let { it.name to it.version })
        assertEquals(listOf("Alpha" to true), state.sources.map { it.source.name to it.enabled })
    }

    @Test
    fun anAddedSiteWhoseIndexIsNotReadYetIsStillLoading() = runTest {
        val model = viewModel(load = false)

        runCurrent()

        assertEquals(true to false, model.uiState.value.let { it.isLoading to it.removed })
    }

    @Test
    fun theSwitchOfASourceHidesItInTheSourcesTabAndShowsItAgain() = runTest {
        val model = viewModel()

        runCurrent()

        val alpha = model.uiState.value.sources.single().source.id

        model.onAction(ExtensionDetailsAction.ToggleSource(alpha))
        runCurrent()

        val hidden = sources.enabledSources.first().map { it.name }
        val switch = model.uiState.value.sources.single().enabled

        model.onAction(ExtensionDetailsAction.ToggleSource(alpha))
        runCurrent()

        assertEquals(listOf("Zeta") to false, hidden to switch)
        assertEquals(listOf("Alpha", "Zeta"), sources.enabledSources.first().map { it.name })
    }

    @Test
    fun anExtensionOfAContentTheMemberDoesNotAllowKeepsItsDetailsWithoutItsSource() = runTest {
        val model = viewModel()

        preferences.hiddenRatings += ContentRating.MIXED
        runCurrent()

        val filtered = model.uiState.value

        preferences.applyRatingsToInstalled.set(false)
        runCurrent()

        val loaded = model.uiState.value

        assertEquals(listOf(true, false), listOf(filtered, loaded).map { it.extension?.filtered })
        assertEquals(listOf(0, 1), listOf(filtered, loaded).map { it.sources.size })
    }

    @Test
    fun disableAllAndEnableAllSwitchEverySourceOfTheExtension() = runTest {
        val model = viewModel()

        runCurrent()
        model.onAction(ExtensionDetailsAction.SetAllSources(enabled = false))
        runCurrent()

        val disabled = model.uiState.value.sources.map { it.enabled }

        model.onAction(ExtensionDetailsAction.SetAllSources(enabled = true))
        runCurrent()

        assertEquals(listOf(false), disabled)
        assertEquals(listOf(true), model.uiState.value.sources.map { it.enabled })
    }

    @Test
    fun removingTheSiteTakesItOutOfTheAddedOnesAndClosesTheScreen() = runTest {
        val model = viewModel()

        runCurrent()
        model.onAction(ExtensionDetailsAction.Remove)
        runCurrent()

        assertEquals(setOf("zeta"), preferences.addedExtensions.get())
        assertTrue(model.uiState.value.removed)
    }

    @Test
    fun anExtensionOfARepositoryOffersItsSettingsUntilItIsRemoved() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val fixture = ExtensionsFixture(SITES, folder.root, dispatcher)
        val phone = ListedExtensions("komga Komga en 1.0.0 personal")
            .phone(folder.root, backgroundScope, dispatcher)

        phone.engine.settings = listOf(SourceSetting.Text("url", "Server", ""))
        phone.addLnReader()
        phone.install("lnreader:komga")
        fixture.index.current()

        val registry = fixture.registry(preferences.addedExtensions, backgroundScope, installed = phone.sources)
        val model = ExtensionDetailsViewModel(SavedStateHandle(mapOf("key" to "lnreader:komga")),
            fixture.list(preferences, phone), SourceListRepository(registry, preferences),
            SiteBrowsingStore(context, network, mainDispatcherRule.dispatcher, mainDispatcherRule.dispatcher))

        runCurrent()

        val shown = model.uiState.value

        model.onAction(ExtensionDetailsAction.Remove)
        runCurrent()

        assertEquals("LNReader", shown.extension?.repository?.title)
        assertEquals(listOf(true), shown.sources.map { it.configurable })
        assertTrue(model.uiState.value.removed)
        assertEquals(0, phone.manager.installed().size)
    }

    @Test
    fun clearingCookiesAffectsOnlyTheSelectedSite() = runTest {
        val model = viewModel()
        val alpha = "https://alpha.example.org/".toHttpUrl()
        val zeta = "https://zeta.example.org/".toHttpUrl()

        listOf(alpha, zeta).forEach { network.cookieJar.saveFromResponse(it, listOfNotNull(Cookie.parse(it, "a=b"))) }
        runCurrent()
        assertEquals(listOf("b"), network.cookieJar.get(alpha).map { it.value })
        model.onAction(ExtensionDetailsAction.ClearCookies)
        runCurrent()

        assertTrue(network.cookieJar.get(alpha).all { it.value.isBlank() })
        assertEquals(listOf("b"), network.cookieJar.get(zeta).map { it.value })
    }
}
