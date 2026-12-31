package com.novelrealm.mobile.feature.reader.passage.text

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.ViewModelProvider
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
import com.novelrealm.mobile.feature.reader.quote.creation.ChapterQuoteAction
import com.novelrealm.mobile.feature.reader.quote.creation.ChapterQuoteViewModel
import com.novelrealm.mobile.feature.reader.quote.kept.KeptQuote
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteRange
import com.novelrealm.mobile.feature.reader.session.ChapterCommunity
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val CHAPTER = 12L
private const val SERVER_CHAPTER = 512L
private const val PARAGRAPH = "Dawn. The tide was rising."
private const val NEXT = "We waited. Dusk."
private const val DOUBLE_TAP_MILLIS = 1_000L

/** The bars lie over the page without taking its gestures. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class ChapterTextPanelTest {
    @get:Rule val screenshots = ScreenshotRule()

    private val compose get() = screenshots.compose

    @Test
    fun aSentenceInAnUnmarkedParagraphOffersItsEmptyThreadWhileTheBarsShow() {
        showReaderWithItsBars(ReaderSettings.DEFAULT)

        touchParagraph { longClick() }

        assertEquals("The tide was rising.", selected())
        compose.onNodeWithText(text(R.string.reader_quote_comment_label)).performClick()
        compose.onNodeWithContentDescription(text(R.string.reader_passage_quote_label)).assertIsDisplayed()
    }

    @Test
    fun aLongPressSelectsTheSentenceWithCommentsHidden() {
        showReaderWithItsBars(ReaderSettings.DEFAULT.copy(inTextComments = false))

        touchParagraph { longClick() }

        assertEquals("The tide was rising.", selected())
        compose.onNodeWithText(text(R.string.reader_quote_cite_label)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.reader_quote_comment_label)).performClick()
        compose.onNodeWithContentDescription(text(R.string.reader_passage_quote_label)).assertIsDisplayed()
    }

    @Test
    fun slidingAcrossParagraphsAndBackKeepsTheFirstSentenceAndWaitsForLift() {
        showReaderWithItsBars(ReaderSettings.DEFAULT)

        val start = compose.onNodeWithText(PARAGRAPH).fetchSemanticsNode().boundsInRoot
        val next = compose.onNodeWithText(NEXT).fetchSemanticsNode().boundsInRoot
        val cite = compose.onNodeWithText(text(R.string.reader_quote_cite_label))

        touchParagraph { down(center) }
        compose.mainClock.advanceTimeBy(DOUBLE_TAP_MILLIS)
        assertEquals("The tide was rising.", selected())
        cite.assertDoesNotExist()

        touchParagraph { moveTo(next.centerLeft - start.topLeft + Offset(2f, 0f)) }
        assertEquals("The tide was rising.\n\nWe waited.", selected())
        assertEquals(start, compose.onNodeWithText(PARAGRAPH).fetchSemanticsNode().boundsInRoot)
        cite.assertDoesNotExist()

        touchParagraph { moveTo(centerLeft + Offset(2f, 0f)) }
        assertEquals(PARAGRAPH, selected())
        cite.assertDoesNotExist()
        touchParagraph { up() }
        cite.assertIsDisplayed()
    }

    @Test
    fun anotherHoldReplacesTheSelectionAndCanGrowUpwardWithMarksHidden() {
        showReaderWithItsBars(ReaderSettings.DEFAULT.copy(inTextComments = false))
        touchParagraph { longClick() }

        val start = compose.onNodeWithText(PARAGRAPH).fetchSemanticsNode().boundsInRoot
        val next = compose.onNodeWithText(NEXT).fetchSemanticsNode().boundsInRoot

        touchParagraph { down(next.centerLeft - start.topLeft + Offset(2f, 0f)) }
        compose.mainClock.advanceTimeBy(DOUBLE_TAP_MILLIS)
        assertEquals("We waited.", selected())
        compose.onNodeWithText(text(R.string.reader_quote_cite_label)).assertDoesNotExist()
        touchParagraph { moveTo(center) }
        assertEquals("The tide was rising.\n\nWe waited.", selected())
        touchParagraph { up() }
        compose.onNodeWithText(text(R.string.reader_quote_cite_label)).assertIsDisplayed()
    }

    @Test
    fun closingAnOpenCardOnThePressKeepsTrackingTheFinger() {
        showReaderWithItsBars(ReaderSettings.DEFAULT)

        val saved = KeptQuote(1, "Dawn.", QuoteRange.inBlock(0, 0, 5))

        compose.runOnIdle { quotes.onAction(ChapterQuoteAction.OpenCard(saved)) }
        touchParagraph { down(centerLeft + Offset(2f, 0f)) }
        compose.mainClock.advanceTimeBy(DOUBLE_TAP_MILLIS)
        assertEquals("Dawn.", selected())
        touchParagraph { moveTo(center) }
        assertEquals(PARAGRAPH, selected())
        compose.onNodeWithText(text(R.string.reader_quote_cite_label)).assertDoesNotExist()
        touchParagraph { up() }
        compose.onNodeWithText(text(R.string.reader_quote_cite_label)).assertIsDisplayed()
    }

    private val quotes get() = ViewModelProvider(compose.activity)[ChapterQuoteViewModel::class]

    private fun selected() = quotes.uiState.value.selection?.textIn(listOf(PARAGRAPH, NEXT))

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
            chapter = ChapterText(CHAPTER, 1, CHAPTER.toDouble(), "The north pass", "$PARAGRAPH\n$NEXT"),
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
