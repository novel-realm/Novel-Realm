package com.novelrealm.mobile.feature.explore.sourcesettings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.lifecycle.SavedStateHandle
import com.novelrealm.mobile.core.data.source.ExtensionsFixture
import com.novelrealm.mobile.core.data.source.sources.SourceListRepository
import com.novelrealm.mobile.core.preference.settings.SourcePreferences
import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class SourceSettingsScreenTest {
    @get:Rule val screenshots = ScreenshotRule()
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun thePageShowsProgressUntilTheSourceLookupEnds() = runTest {
        val preferences = SourcePreferences(InMemoryPreferenceStore())
        val fixture = ExtensionsFixture(emptyList(), folder.root, StandardTestDispatcher(testScheduler))
        val registry = fixture.registry(preferences.addedExtensions, backgroundScope)
        val model = SourceSettingsViewModel(SavedStateHandle(mapOf("sourceId" to 1L)),
            SourceListRepository(registry, preferences))

        screenshots.show { SourceSettingsScreen(SourceSettingsNavigation({}), viewModel = model) }

        val loading = screenshots.compose.onNodeWithContentDescription("Chargement")

        loading.assertIsDisplayed()
        runCurrent()
        loading.assertDoesNotExist()
    }
}
