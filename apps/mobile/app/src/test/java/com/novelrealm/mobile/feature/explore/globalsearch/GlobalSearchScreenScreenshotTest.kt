package com.novelrealm.mobile.feature.explore.globalsearch

import com.novelrealm.mobile.core.data.source.sources.SourceEntry
import com.novelrealm.mobile.core.database.networkNovel
import com.novelrealm.mobile.feature.explore.sourcesearch.SearchItemResult
import com.novelrealm.mobile.feature.explore.sourcesearch.SourceSearch
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The global search: a row of covers per source, a source still searching, one that failed, one with nothing. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class GlobalSearchScreenScreenshotTest {
    @get:Rule val screenshots = ScreenshotRule()

    @Test
    fun eachSourceShowsWhatItsSearchFound() {
        val novels = listOf("La Mer des brumes", "Marées d’automne", "Le Phare", "Sel et sable")
            .mapIndexed { index, title ->
                MutableStateFlow(networkNovel(title, url = "/novels/$index").copy(id = index + 1L,
                    thumbnailUrl = "cover-$index"))
            }
        val state = GlobalSearchUiState(searchQuery = "mer", items = listOf(
            SourceSearch(SourceEntry(1, "Brumes et Lanternes", "fr", true, pinned = true),
                SearchItemResult.Success(novels)),
            SourceSearch(SourceEntry(2, "Lumière Nocturne", "fr", true, pinned = true), SearchItemResult.Loading),
            SourceSearch(SourceEntry(3, "Tidewater Tales", "en", true, pinned = true),
                SearchItemResult.Error(IOException("offline"))),
            SourceSearch(SourceEntry(4, "Polyglotte", "all", false, pinned = true),
                SearchItemResult.Success(emptyList())),
        ))

        val navigation = GlobalSearchNavigation({}, {}, { _, _ -> })

        screenshots.capture("global-search") {
            GlobalSearchContent(state, navigation, {})
        }
    }
}
