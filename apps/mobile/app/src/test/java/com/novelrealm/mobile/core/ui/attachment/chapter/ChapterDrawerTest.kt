package com.novelrealm.mobile.core.ui.attachment.chapter

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import com.novelrealm.mobile.core.designsystem.sheetmotion.rememberSheetExit
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.ui.attachment.drawer.AttachmentRequest
import com.novelrealm.mobile.core.ui.attachment.drawer.SelectedChapter
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class ChapterDrawerTest {
    @get:Rule val compose = createComposeRule()

    @Test
    @Config(qualifiers = "fr")
    fun aFractionalChapterUsesTheReadersDecimalMark() {
        val row = ChapterOption(SelectedChapter(1, "La digue", 12.1), false)

        assertEquals("Ch. 12,1 - La digue", row.label.resolve(RuntimeEnvironment.getApplication()))
    }

    @Test
    fun aReadChapterStaysAsLegibleAndSelectableAsAnUnreadOne() = runTest {
        val first = SelectedChapter(1, "Forest", 1.0)
        val next = SelectedChapter(2, "Tower", 2.0)
        val index = ChapterIndex(null) { listOf(ChapterOption(first, true), ChapterOption(next, false)) }
        val state = ChapterDrawerState(this, StandardTestDispatcher(testScheduler), flowOf(index))

        var picked: SelectedChapter? = null
        val request = AttachmentRequest.Chapters(1, null) { picked = it }

        compose.setContent { NovelRealmTheme { ChapterDrawer(state, request, rememberSheetExit {}) } }
        testScheduler.advanceUntilIdle()

        assertEquals(ink("Tower"), ink("Forest"))
        compose.onNodeWithText("Forest", substring = true).performClick()
        assertEquals(first, picked)
    }

    private fun ink(title: String) = mutableListOf<TextLayoutResult>().also { results ->
        val node = compose.onNodeWithText(title, substring = true, useUnmergedTree = true).fetchSemanticsNode()

        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
    }.single().layoutInput.style.color
}
