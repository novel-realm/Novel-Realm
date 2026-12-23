package com.novelrealm.mobile.feature.explore.globalsearch

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.onNodeWithText
import com.novelrealm.mobile.core.data.source.sources.SourceEntry
import com.novelrealm.mobile.feature.explore.sourcesearch.SearchItemResult
import com.novelrealm.mobile.feature.explore.sourcesearch.SourceSearch
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import java.io.IOException
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val SOURCES = 12L

/** The rows of a global search reorder as the sources answer: the list stays at its top while they do. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class GlobalSearchScreenTest {
    @get:Rule val screen = ScreenshotRule()

    @Test
    fun theTopOfTheListStaysShownWhenItsFirstRowSinksBelowTheOthers() {
        val searches = (1..SOURCES).map { id ->
            SourceSearch(SourceEntry(id, "Source $id", "fr", true, pinned = false),
                SearchItemResult.Error(IOException("offline")))
        }

        var state by mutableStateOf(GlobalSearchUiState(searchQuery = "mer", items = searches))
        val navigation = GlobalSearchNavigation({}, {}, { _, _ -> })
        screen.show { GlobalSearchContent(state, navigation, {}) }
        screen.compose.onNodeWithText("Source 1").assertIsDisplayed()

        state = state.copy(items = searches.drop(1) + searches.first())
        screen.compose.waitForIdle()

        screen.compose.onNodeWithText("Source 2").assertIsDisplayed()
    }

    @Test
    fun theSourceOfTheNovelAMigrationSearchesForIsMarked() {
        val searches = (1..2L).map { id ->
            SourceSearch(SourceEntry(id, "Source $id", "fr", true, pinned = false),
                SearchItemResult.Error(IOException("offline")))
        }

        val state = GlobalSearchUiState(searchQuery = "mer", items = searches, picking = true, currentSourceId = 2)
        val navigation = GlobalSearchNavigation({}, {}, { _, _ -> })
        screen.show { GlobalSearchContent(state, navigation, {}) }

        screen.compose.onNodeWithText("Source 1").assertIsDisplayed()
        screen.compose.onNodeWithText("▶ Source 2").assertIsDisplayed()
    }

    @Test
    fun aSearchThatWaitsForItsTitleLeavesTheKeyboardClosed() {
        var state by mutableStateOf(GlobalSearchUiState(searchQuery = null, picking = true))
        screen.show { GlobalSearchContent(state, GlobalSearchNavigation({}, {}, { _, _ -> }), {}) }

        state = state.copy(searchQuery = "La Mer des brumes")
        screen.compose.waitForIdle()

        screen.compose.onNodeWithText("La Mer des brumes").assertIsNotFocused()
    }
}
