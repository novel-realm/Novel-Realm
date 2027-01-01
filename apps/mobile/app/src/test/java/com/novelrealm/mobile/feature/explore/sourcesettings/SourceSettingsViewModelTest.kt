package com.novelrealm.mobile.feature.explore.sourcesettings

import androidx.lifecycle.SavedStateHandle
import com.novelrealm.mobile.core.data.extension.ListedExtensions
import com.novelrealm.mobile.core.data.extension.addLnReader
import com.novelrealm.mobile.core.data.source.ExtensionsFixture
import com.novelrealm.mobile.core.data.source.online.HttpSource
import com.novelrealm.mobile.core.data.source.setting.SourceSetting
import com.novelrealm.mobile.core.data.source.sources.SourceListRepository
import com.novelrealm.mobile.core.preference.settings.SourcePreferences
import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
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

private val SERVER = SourceSetting.Text("url", "Server", "")
private val PASSWORD = SourceSetting.Text("password", "Password", "")

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], application = ScreenshotApplication::class)
class SourceSettingsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private suspend fun TestScope.viewModels(): () -> SourceSettingsViewModel {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val phone = ListedExtensions("komga Komga en 1.0.0 personal")
            .phone(folder.root, backgroundScope, dispatcher)

        phone.engine.settings = listOf(SERVER, PASSWORD)
        phone.addLnReader()
        phone.install("lnreader:komga")

        val preferences = SourcePreferences(InMemoryPreferenceStore(), deviceLanguage = "en")
        val registry = ExtensionsFixture(emptyList(), folder.root, dispatcher)
            .registry(preferences.addedExtensions, backgroundScope, installed = phone.sources)

        return {
            SourceSettingsViewModel(SavedStateHandle(mapOf("sourceId" to HttpSource.generateId("lnreader:komga"))),
                SourceListRepository(registry, preferences))
        }
    }

    @Test
    fun aSettingIsKeptAtOnceAndFoundWhenThePageOpensAgain() = runTest {
        val open = viewModels()
        val page = open()

        runCurrent()
        page.onAction(SourceSettingsAction.Change(SERVER.copy(value = "https://home.example.org")))
        page.onAction(SourceSettingsAction.Change(PASSWORD.copy(value = "secret")))
        runCurrent()

        val again = open()

        runCurrent()

        assertEquals("Komga", again.uiState.value.name)
        assertEquals(listOf("https://home.example.org", "secret"),
            again.uiState.value.settings.map { (it as SourceSetting.Text).value })
    }
}
