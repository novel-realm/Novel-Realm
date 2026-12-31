package com.novelrealm.mobile.feature.reader.page

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.feature.reader.chapter.ReaderAction
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class ReaderBarsContentTest {
    @get:Rule val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val actions = mutableListOf<ReaderAction>()

    private fun open(url: String?) {
        val content = ReaderBarsContent("One", "Book", false, false, false, Color.White, url)

        compose.setContent {
            NovelRealmTheme { ReaderTopBar(true, content) { actions.add(it) } }
        }

        compose.onNodeWithContentDescription(context.getString(R.string.reader_bar_more_options_description))
            .performClick()
    }

    @Test
    fun theMenuStartsWithTheQuotesOfTheMemberWhichOpenTheirDrawer() {
        open("https://example.org/book/1")

        val lines = listOf(R.string.ui_attachment_quotes_title, R.string.reader_site_open_webview_label,
            R.string.webview_open_in_browser_label, R.string.common_share, R.string.reader_bar_send_message_description)
            .map(context::getString)
        val shown = compose.onAllNodes(hasClickAction() and hasAnyAncestor(isPopup())).fetchSemanticsNodes()

        assertEquals(lines, shown.map { it.config[SemanticsProperties.Text].single().text })

        val quote = compose.onNodeWithText(lines.first(), useUnmergedTree = true).fetchSemanticsNode()
        val web = compose.onNodeWithText(lines[1], useUnmergedTree = true).fetchSemanticsNode()

        assertTrue(quote.boundsInRoot.left > web.boundsInRoot.left)

        compose.onNodeWithText(lines.first()).performClick()
        compose.waitForIdle()

        assertEquals(listOf(ReaderAction.OpenQuotes), actions)
    }

    @Test
    fun aPublicPageEnablesExternalActionsAndOpensTheCurrentChapter() {
        val url = "https://example.org/book/1"

        open(url)
        compose.onNodeWithText(context.getString(R.string.common_share)).assertExists()
        compose.onNodeWithText(context.getString(R.string.webview_open_in_browser_label)).assertExists()
        compose.onNodeWithText(context.getString(R.string.reader_site_open_webview_label)).performClick()
        compose.waitForIdle()

        assertEquals(listOf(ReaderAction.OpenWebView(url)), actions)
        compose.onNodeWithText(context.getString(R.string.reader_site_open_webview_label)).assertDoesNotExist()
    }

    @Test
    fun theTitleLeadsToThePageOfItsNovelOnceTheNovelIsKnown() {
        var novelId by mutableStateOf<Long?>(null)

        compose.setContent {
            val content = ReaderBarsContent("Dune", "Chapter 3", false, false, false, Color.White, null, novelId)
            NovelRealmTheme { ReaderTopBar(true, content) { actions.add(it) } }
        }

        compose.onNodeWithText("Chapter 3").assertHasNoClickAction()
        novelId = 7
        compose.onNodeWithText("Dune").performClick()
        compose.waitForIdle()

        assertEquals(listOf(ReaderAction.OpenNovel(7)), actions)
    }

    @Test
    fun aChapterWithoutAPublicPageKeepsTheQuotesAndCanStillBeSentInAMessage() {
        open(null)
        compose.onNodeWithText(context.getString(R.string.ui_attachment_quotes_title)).assertExists()
        compose.onNodeWithText(context.getString(R.string.common_share)).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.webview_open_in_browser_label)).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.reader_site_open_webview_label)).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.reader_bar_send_message_description)).performClick()
        compose.waitForIdle()

        assertEquals(listOf(ReaderAction.SendTo), actions)
    }
}
