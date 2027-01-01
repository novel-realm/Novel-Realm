package com.novelrealm.mobile.feature.settings.explore

import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.extension.PhoneOfExtensions
import com.novelrealm.mobile.core.data.extension.repos.RepositoryLink
import com.novelrealm.mobile.core.data.source.SiteAnswer
import com.novelrealm.mobile.core.data.source.SiteStub
import com.novelrealm.mobile.core.data.source.definition.ContentRating
import com.novelrealm.mobile.core.preference.settings.SourcePreferences
import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Mihon's settings of its browse: what a browse hides, the repositories, and the content the extensions may hold. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class ExploreSettingsScreenTest {
    @get:Rule val screen = ScreenshotRule()
    @get:Rule val folder = TemporaryFolder()

    private val dispatcher = UnconfinedTestDispatcher()
    private val preferences = SourcePreferences(InMemoryPreferenceStore(), deviceLanguage = "en")
    private val phone by lazy {
        PhoneOfExtensions(folder.root, CoroutineScope(dispatcher), dispatcher, SiteStub { SiteAnswer("") })
    }

    private fun words(id: Int): String = screen.compose.activity.getString(id)

    private fun press(id: Int) = screen.compose.onNodeWithText(words(id)).performClick()

    private fun pressInWindow(id: Int) =
        screen.compose.onNode(hasText(words(id)) and hasAnyAncestor(isDialog())).performClick()

    private fun show(onRepositories: () -> Unit = {}) {
        val model = ExploreSettingsViewModel(preferences, phone.store)

        screen.show { ExploreSettingsScreen(ExploreSettingsNavigation({}, onRepositories), viewModel = model) }
        screen.compose.waitForIdle()
    }

    @Test
    fun thePageCountsTheRepositoriesAndOpensThem() {
        var opened = false

        runBlocking { phone.store.add(phone.store.find("https://example.org/list.json") as RepositoryLink.Found) }
        show { opened = true }
        screen.record("settings-explore")

        screen.compose.onNodeWithText(
            screen.compose.activity.resources.getQuantityString(R.plurals.explore_repositories_count, 1, 1))
            .assertExists()
        press(R.string.explore_repositories_title)

        assertTrue(opened)
    }

    @Test
    fun theContentAllowedIsReadOnItsRowAndChangesOnlyOnceApplied() {
        show()
        press(R.string.settings_explore_content_label)
        pressInWindow(R.string.settings_explore_mixed_label)

        val before = preferences.hiddenRatings.get()

        pressInWindow(R.string.common_apply)

        assertEquals(emptySet<ContentRating>(), before)
        assertEquals(setOf(ContentRating.MIXED), preferences.hiddenRatings.get())
        screen.compose.onNodeWithText(listOf(R.string.settings_explore_safe_label,
            R.string.explore_extension_adult_label).joinToString { words(it) }).assertExists()
    }

    @Test
    fun theTwoSwitchesKeepTheChoiceOfTheMember() {
        show()

        val before = preferences.hideInLibraryItems.get() to preferences.applyRatingsToInstalled.get()

        press(R.string.settings_explore_hide_library_label)
        press(R.string.settings_explore_installed_label)

        assertEquals(false to true, before)
        assertTrue(preferences.hideInLibraryItems.get())
        assertFalse(preferences.applyRatingsToInstalled.get())
    }
}
