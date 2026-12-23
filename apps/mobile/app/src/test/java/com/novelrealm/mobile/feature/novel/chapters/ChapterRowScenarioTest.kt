package com.novelrealm.mobile.feature.novel.chapters

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.download.queue.Download
import com.novelrealm.mobile.core.database.SEED_TIME
import com.novelrealm.mobile.core.database.networkChapter
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.preference.library.LibraryPreferences.ChapterSwipe
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class ChapterRowScenarioTest {
    @get:Rule val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val actions = ChapterRowActions({}, { _, _, _ -> }, { _, _ -> })

    private fun row(number: Int, removed: Boolean) = ChapterRowUiState(
        networkChapter(1, number).copy(id = number.toLong(), removedAt = SEED_TIME.takeIf { removed }),
        "Chapter $number", "2 Dec 2026", selected = false, selectionActive = false,
        ChapterSwipes(ChapterSwipe.Disabled, ChapterSwipe.Disabled), Download.State.DOWNLOADED)

    private fun stateOf(title: String) = compose.onNodeWithText(title).fetchSemanticsNode().config
        .getOrNull(SemanticsProperties.StateDescription)

    @Test
    fun aChapterTheSiteRemovedSaysSoOnItsRowAndToAScreenReader() {
        val removed = context.getString(R.string.novel_chapter_removed_state)
        val unread = context.getString(R.string.common_unread_state)

        compose.setContent {
            NovelRealmTheme {
                Column {
                    ChapterRow(row(1, removed = true), actions)
                    ChapterRow(row(2, removed = false), actions)
                }
            }
        }

        assertEquals(1, compose.onAllNodesWithText(removed, substring = true, useUnmergedTree = true)
            .fetchSemanticsNodes().size)
        assertEquals("$unread, $removed" to unread, stateOf("Chapter 1") to stateOf("Chapter 2"))
    }
}
