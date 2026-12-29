package com.novelrealm.mobile.feature.reader.page

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.onNodeWithText
import com.novelrealm.mobile.core.data.chaptertext.ChapterText
import com.novelrealm.mobile.feature.reader.chapter.ReaderContent
import com.novelrealm.mobile.feature.reader.chapter.ReaderRoute
import com.novelrealm.mobile.feature.reader.chapter.ReaderUiState
import com.novelrealm.mobile.feature.reader.chapter.provideThePanels
import com.novelrealm.mobile.feature.reader.chapter.readerNavigation
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class ChapterPageTest {
    @get:Rule val screenshots = ScreenshotRule()

    @Test
    fun theListKeepsItsParagraphsUntilAnotherChapterReplacesIt() {
        val first = ChapterText(1, 1, 1.0, "Evening", "The sun went down.")
        val next = ChapterText(2, 1, 2.0, "Morning", "The tide came in.")
        val reading = mutableStateOf(ReaderUiState(route = ReaderRoute(first.id), chapter = first, isLoading = false))
        val compose = screenshots.compose

        screenshots.provideThePanels(NO_CHAPTER_ID)
        screenshots.show { ReaderContent(reading.value, readerNavigation(), {}) }

        val list = compose.onNode(hasScrollToIndexAction()).fetchSemanticsNode().layoutInfo

        compose.runOnIdle { reading.value = reading.value.copy(isRead = true) }
        compose.runOnIdle { assertTrue(list.isAttached) }

        compose.runOnIdle { reading.value = reading.value.copy(chapter = next) }
        compose.onNodeWithText(next.content).assertExists()
        compose.runOnIdle { assertFalse(list.isAttached) }
    }
}
