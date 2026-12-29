package com.novelrealm.mobile.feature.reader.passage.text

import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.chaptertext.ChapterText
import com.novelrealm.mobile.core.data.chaptertext.CommunityLink
import com.novelrealm.mobile.core.preference.reader.ReaderSettings
import com.novelrealm.mobile.feature.reader.chapter.ReaderContent
import com.novelrealm.mobile.feature.reader.chapter.ReaderRoute
import com.novelrealm.mobile.feature.reader.chapter.ReaderUiState
import com.novelrealm.mobile.feature.reader.chapter.provideThePanels
import com.novelrealm.mobile.feature.reader.chapter.readerNavigation
import com.novelrealm.mobile.feature.reader.page.Community
import com.novelrealm.mobile.feature.reader.session.ChapterCommunity
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val CHAPTER = 12L
private const val SERVER_CHAPTER = 512L
private const val PARAGRAPH = "The tide was rising."
private const val DOUBLE_TAP_MILLIS = 1_000L

/** The bars lie over the page without taking its gestures. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class ChapterTextPanelTest {
    @get:Rule val screenshots = ScreenshotRule()

    private val compose get() = screenshots.compose

    @Test
    fun aLongPressOpensTheCommentsOfAParagraphWhileTheBarsShow() {
        showReaderWithItsBars(ReaderSettings.DEFAULT)

        touchParagraph { longClick() }

        compose.onNodeWithContentDescription(text(R.string.reader_passage_quote_label)).assertIsDisplayed()
    }

    @Test
    fun aLongPressSelectsAWordWhileTheBarsShowWithoutCommentsInTheText() {
        showReaderWithItsBars(ReaderSettings.DEFAULT.copy(inTextComments = false))

        touchParagraph { longClick() }

        compose.onNodeWithText(text(R.string.reader_quote_cite_label)).assertIsDisplayed()
    }

    @Test
    fun aDoubleTapOffersTheReactionsOfAParagraphWhileTheBarsShow() {
        showReaderWithItsBars(ReaderSettings.DEFAULT)

        touchParagraph { doubleClick() }

        compose.onNodeWithContentDescription(text(R.string.ui_reactions_more_description)).assertIsDisplayed()
    }

    private fun showReaderWithItsBars(settings: ReaderSettings) {
        val reading = ReaderUiState(
            route = ReaderRoute(CHAPTER),
            preferences = settings,
            isLoading = false,
            chapter = ChapterText(CHAPTER, 1, CHAPTER.toDouble(), "The north pass", PARAGRAPH),
            community = ChapterCommunity(Community.READY, CommunityLink(SERVER_CHAPTER, CHAPTER, 7)),
        )

        screenshots.provideThePanels(SERVER_CHAPTER)
        screenshots.show { ReaderContent(reading, readerNavigation(), {}) }

        // A tap waits for the second one of a double tap.
        compose.onNodeWithText(PARAGRAPH).performClick()
        compose.mainClock.advanceTimeBy(DOUBLE_TAP_MILLIS)
        compose.onNodeWithContentDescription(text(R.string.reader_bar_more_options_description)).assertIsDisplayed()
    }

    private fun touchParagraph(gesture: TouchInjectionScope.() -> Unit) {
        compose.onNodeWithText(PARAGRAPH).performTouchInput(gesture)
        compose.waitForIdle()
    }

    private fun text(id: Int) = compose.activity.getString(id)
}
