package com.novelrealm.mobile.feature.updates.rows

import android.content.Context
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.chapter.ChapterPosition
import com.novelrealm.mobile.core.data.novel.NovelCover
import com.novelrealm.mobile.core.data.updates.UpdatesWithRelations
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.ui.date.LocalDay
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import java.time.Clock
import kotlin.time.Instant
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private fun update(id: Long, name: String, number: Double) = UpdatesItem(UpdatesWithRelations(
    novelId = 1, novelTitle = "A River", chapterId = id, chapterName = name, chapterNumber = number,
    scanlator = null, chapterUrl = "/chapter/$id", read = false, bookmark = false, position = ChapterPosition.START,
    blockCount = null, sourceId = 1, dateFetch = Instant.parse("2025-03-02T10:00:00Z"),
    coverData = NovelCover(1, 1, isNovelFavorite = true, url = null, lastModified = null)))

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class UpdatesUiItemTest {
    @get:Rule val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun aChapterWithoutATitleShowsItsNumberOrTheWordAloneWithoutOne() {
        val models = listOf(update(1, "", 21.0), update(2, "", -1.0), update(3, "The flood", 22.0))
            .map { UpdatesUiModel.Item(it) }

        compose.setContent {
            NovelRealmTheme {
                LazyColumn { updatesUiItems(models, selectionMode = false, LocalDay.from(Clock.systemUTC())) {} }
            }
        }

        compose.onNodeWithText(context.getString(R.string.common_chapter_number, "21"), useUnmergedTree = true)
            .assertExists()
        compose.onNodeWithText(context.getString(R.string.common_chapter_label), useUnmergedTree = true).assertExists()
        compose.onNodeWithText("The flood", useUnmergedTree = true).assertExists()
    }
}
