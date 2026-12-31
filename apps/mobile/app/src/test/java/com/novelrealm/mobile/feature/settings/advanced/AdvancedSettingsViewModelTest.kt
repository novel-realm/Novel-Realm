package com.novelrealm.mobile.feature.settings.advanced

import android.content.Context
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.libraryupdate.work.StartMetadataUpdate
import com.novelrealm.mobile.core.data.sitenetwork.SiteBrowsingStore
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.preference.settings.NetworkPreferences
import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
import com.novelrealm.mobile.core.sitenetwork.dns.DohProvider
import com.novelrealm.mobile.core.sitenetwork.sites.SiteNetwork
import com.novelrealm.mobile.core.sitenetwork.sites.SiteNetworkConfig
import com.novelrealm.mobile.core.sitenetwork.sites.SiteUserAgent
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.ScreenshotApplication
import java.io.File
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], application = ScreenshotApplication::class)
class AdvancedSettingsViewModelTest {

    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val context: Context = RuntimeEnvironment.getApplication()

    private val settings = NetworkPreferences(InMemoryPreferenceStore(), isDebugBuild = false)

    private val network = SiteNetwork(SiteNetworkConfig(context, File(context.cacheDir, "sites"), null,
        SiteUserAgent({ 150 }) { settings.defaultUserAgent.get().ifEmpty { null } }))

    private var updating = false

    // Built inside each test, once the rule has given the ViewModels their main dispatcher.
    private val viewModel by lazy {
        AdvancedSettingsViewModel(settings,
            SiteBrowsingStore(context, network, mainDispatcher.dispatcher, mainDispatcher.dispatcher),
            StartMetadataUpdate { (!updating).also { updating = true } })
    }

    private val state get() = viewModel.uiState.value

    private val defaultUserAgent = network.userAgent.default()

    private fun notices() = state.notices.map { it.message }

    @Test
    fun theSitesResolveWithTheSystemAndSeeTheDefaultUserAgentAtFirst() {
        assertEquals(null, state.doh)
        assertEquals(defaultUserAgent, state.userAgent)
        assertFalse(state.customUserAgent)
    }

    @Test
    fun refreshingCoversReportsBothTheStartAndAnUpdateAlreadyRunning() {
        viewModel.onAction(AdvancedSettingsAction.RefreshCovers)
        viewModel.onAction(AdvancedSettingsAction.RefreshCovers)

        assertEquals(listOf(UiText.Resource(R.string.library_updating_library_message),
            UiText.Resource(R.string.library_update_running_message)), notices())
    }

    @Test
    fun aNewProviderAsksForARestartAndTheSameOneAsksNothing() {
        viewModel.onAction(AdvancedSettingsAction.ChooseDoh(DohProvider.GOOGLE))
        viewModel.onAction(AdvancedSettingsAction.ChooseDoh(DohProvider.GOOGLE))

        assertEquals(DohProvider.GOOGLE, state.doh)
        assertEquals(DohProvider.GOOGLE.id, settings.dohProvider.get())
        assertEquals(listOf(UiText.Resource(R.string.settings_restart_required_message)), notices())
    }

    @Test
    fun theVerboseLoggingTurnsOnAndAsksForARestart() {
        assertFalse(state.verboseLogging)

        viewModel.onAction(AdvancedSettingsAction.SetVerboseLogging(true))

        assertTrue(state.verboseLogging)
        assertTrue(settings.verboseLogging.get())
        assertEquals(listOf(UiText.Resource(R.string.settings_restart_required_message)), notices())
    }

    @Test
    fun theMembersUserAgentStandsUntilItIsReset() {
        viewModel.onAction(AdvancedSettingsAction.EditUserAgent("Member agent"))

        assertEquals("Member agent", state.userAgent)
        assertTrue(state.customUserAgent)

        viewModel.onAction(AdvancedSettingsAction.ResetUserAgent)

        assertEquals(defaultUserAgent, state.userAgent)
        assertFalse(state.customUserAgent)
    }

    @Test
    fun theDefaultTypedBackIsNoChoiceOfTheMembers() {
        viewModel.onAction(AdvancedSettingsAction.EditUserAgent("Member agent"))
        viewModel.onAction(AdvancedSettingsAction.EditUserAgent(" $defaultUserAgent "))

        assertFalse(state.customUserAgent)
        assertFalse(settings.defaultUserAgent.isSet())
    }

    @Test
    fun aUserAgentNoHeaderCanCarryIsRefusedWithANotice() {
        viewModel.onAction(AdvancedSettingsAction.EditUserAgent("Agent\u0001"))

        assertFalse(state.customUserAgent)
        assertEquals(listOf(UiText.Resource(R.string.settings_user_agent_invalid_message)), notices())
    }

    @Test
    fun clearingCookiesAndWebViewDataReportsEachResultOnce() {
        val site = "https://novels.example/".toHttpUrl()
        network.cookieJar.saveFromResponse(site, listOfNotNull(Cookie.parse(site, "a=b")))
        assertEquals(listOf("b"), network.cookieJar.get(site).map { it.value })

        viewModel.onAction(AdvancedSettingsAction.ClearCookies)
        viewModel.onAction(AdvancedSettingsAction.ClearWebViewData)

        assertTrue(network.cookieJar.get(site).all { it.value.isBlank() })
        assertEquals(listOf(UiText.Resource(R.string.settings_cookies_cleared_message),
            UiText.Resource(R.string.settings_webview_data_cleared_message)), notices())

        state.notices.forEach { viewModel.onAction(AdvancedSettingsAction.NoticeShown(it.id)) }

        assertTrue(state.notices.isEmpty())
    }
}
