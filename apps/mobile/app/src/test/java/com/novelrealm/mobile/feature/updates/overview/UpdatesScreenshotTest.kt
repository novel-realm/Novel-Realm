package com.novelrealm.mobile.feature.updates.overview

import com.novelrealm.mobile.core.data.chapter.ChapterPosition
import com.novelrealm.mobile.core.data.novel.NovelCover
import com.novelrealm.mobile.core.data.updates.UpdatesWithRelations
import com.novelrealm.mobile.core.preference.checkbox.TriStateFilter
import com.novelrealm.mobile.feature.updates.filter.UpdatesCategoryFilter
import com.novelrealm.mobile.feature.updates.filter.UpdatesFilterDialog
import com.novelrealm.mobile.feature.updates.filter.UpdatesSettingsUiState
import com.novelrealm.mobile.feature.updates.rows.UpdatesItem
import com.novelrealm.mobile.feature.updates.rows.toUpdatesUiModels
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import java.time.ZoneId
import kotlin.time.Instant
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private val UPDATES = listOf(
    update(1, "Les Brumes de Lanterne-Haute", "Chapitre 13 : Le phare", "2025-03-02T19:45:00Z"),
    update(2, "Les Brumes de Lanterne-Haute", "Chapitre 12 : La marée", "2025-03-02T19:45:00Z")
        .copy(position = ChapterPosition(18, 0), blockCount = 40),
    update(3, "Tidewater Tales", "Chapter 4: Undertow", "2025-03-02T08:10:00Z").copy(bookmark = true),
    update(4, "Tidewater Tales", "Chapter 3: Low tide", "2025-02-27T21:00:00Z").copy(read = true),
)

private fun update(id: Long, title: String, chapter: String, fetched: String) = UpdatesWithRelations(
    novelId = title.length.toLong(), novelTitle = title, chapterId = id, chapterName = chapter,
    chapterNumber = id.toDouble(), scanlator = null, chapterUrl = "/chapter/$id", read = false, bookmark = false,
    position = ChapterPosition.START, blockCount = null, sourceId = 1, dateFetch = Instant.parse(fetched),
    coverData = NovelCover(title.length.toLong(), 1, isNovelFavorite = true, url = null, lastModified = null))

private fun state(selected: Set<Long> = emptySet()): UpdatesUiState {
    val items = UPDATES.map { UpdatesItem(it, it.chapterId in selected) }

    return UpdatesUiState(isLoading = false, items = items,
        uiModels = items.toUpdatesUiModels(ZoneId.of("Europe/Paris")))
}

/** Updates as Mihon draws them: the chapters found under their day, the unread, the started and the bookmarked. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class UpdatesScreenshotTest {
    @get:Rule val screenshots = ScreenshotRule()

    @Test
    fun theChaptersFoundStandUnderTheirDayBelowTheLastLibraryUpdate() {
        screenshots.capture("updates-list") { UpdatesContent(state(), {}) }
    }

    @Test
    fun aSelectionTintsItsRows() {
        screenshots.capture("updates-selection") { UpdatesContent(state(selected = setOf(2, 3)), {}) }
    }

    @Test
    fun noUpdateMatchingTheFiltersSaysSo() {
        screenshots.capture("updates-empty-filtered") {
            UpdatesContent(UpdatesUiState(isLoading = false, hasActiveFilters = true), {})
        }
    }

    @Test
    fun theFilterSheetListsTheStatesOfTheChapters() {
        val filters = UpdatesSettingsUiState(unread = TriStateFilter.ENABLED_IS,
            bookmarked = TriStateFilter.ENABLED_NOT, categories = listOf(
                UpdatesCategoryFilter("0", "", TriStateFilter.DISABLED),
                UpdatesCategoryFilter("1", "Été", TriStateFilter.ENABLED_IS)))

        screenshots.captureDialog("updates-filter-dialog") { UpdatesFilterDialog(filters, {}, {}) }
    }
}
