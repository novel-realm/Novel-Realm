package com.novelrealm.mobile.feature.reader.chapter

import android.view.Window
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.novelrealm.mobile.core.data.chaptertext.ChapterText
import com.novelrealm.mobile.core.database.networkChapter
import com.novelrealm.mobile.core.designsystem.surface.NrBarsLook
import com.novelrealm.mobile.core.designsystem.surface.NrSystemBars
import com.novelrealm.mobile.core.preference.reader.ReaderSettings
import com.novelrealm.mobile.core.preference.reader.ReaderTheme
import com.novelrealm.mobile.feature.reader.overlay.barsShown
import com.novelrealm.mobile.feature.reader.overlay.dismissControls
import com.novelrealm.mobile.feature.reader.overlay.tapPage
import com.novelrealm.mobile.feature.reader.page.ChapterKeys
import com.novelrealm.mobile.feature.reader.page.ChapterList
import com.novelrealm.mobile.feature.reader.page.NO_CHAPTER_ID
import com.novelrealm.mobile.feature.reader.page.PassageFocus
import com.novelrealm.mobile.feature.reader.page.ReaderChromeState
import com.novelrealm.mobile.feature.reader.page.ReaderScreenState
import com.novelrealm.mobile.feature.reader.page.quoteSelection
import com.novelrealm.mobile.feature.reader.passage.text.NO_BLOCK
import com.novelrealm.mobile.feature.reader.quote.kept.KeptQuote
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteRange
import com.novelrealm.mobile.feature.reader.session.ViewerChapters
import com.novelrealm.mobile.feature.reader.swipe.ChapterSwipeState
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val CHAPTER = 12L
private const val SERVER_CHAPTER = 512L
private const val PASSAGE = 1

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class ReaderEffectTest {
    @get:Rule val compose = createComposeRule()

    private val blocks = listOf("The sea fell back.", "The tide was rising.")
    private val page = ChapterList(LazyListState(), blocks)
    private val quote = quoteSelection(blocks)
    private val focus = PassageFocus(requestedBlock = PASSAGE)
    private val chapter = ReaderUiState(isLoading = false,
        chapter = ChapterText(CHAPTER, 1, CHAPTER.toDouble(), "The tide", blocks.joinToString("\n")))

    private var screen by mutableStateOf(screenOf(NO_CHAPTER_ID))

    private fun screenOf(chapterId: Long) = ReaderScreenState(ChapterKeys(CHAPTER, chapterId), quote,
        ReaderChromeState(), page, ChapterSwipeState(thresholdPx = 100f, maxTravelPx = 200f), focus)

    private val last = ViewerChapters(networkChapter(1, 1).copy(id = CHAPTER), null, null, rank = 1, count = 1)
    private var viewer by mutableStateOf<ViewerChapters?>(last)

    @Composable
    private fun ReadingPage(short: Boolean = false, route: ReaderRoute = chapter.route) {
        ReaderEffect(chapter.copy(viewer = viewer, route = route), screen, {})
        LazyColumn(state = page.state) {
            items(page.endItem + 1) { Spacer(Modifier.fillParentMaxHeight(if (short) 0.1f else 1f)) }
        }
    }

    @Test
    fun theReaderAndPhoneBarsReturnOnlyWhenTheLastChapterReachesItsVeryEnd() {
        lateinit var window: Window
        compose.setContent {
            window = LocalActivity.current!!.window
            NrSystemBars(NrBarsLook(lightBackground = false))
            ReadingPage()
        }

        fun checkBars(visible: Boolean) = compose.runOnIdle {
            val insets = requireNotNull(ViewCompat.getRootWindowInsets(window.decorView))

            assertEquals(visible, screen.barsShown)
            assertEquals(visible, insets.isVisible(WindowInsetsCompat.Type.statusBars()))
            assertEquals(visible, insets.isVisible(WindowInsetsCompat.Type.navigationBars()))
        }

        checkBars(false)
        compose.runOnIdle { page.state.requestScrollToItem(page.endItem - 1, 1) }
        checkBars(false)
        compose.runOnIdle { page.state.requestScrollToItem(page.endItem) }
        checkBars(true)
        compose.runOnIdle { screen.tapPage() }
        checkBars(false)
        compose.runOnIdle { page.state.requestScrollToItem(0) }
        checkBars(false)
        compose.runOnIdle { page.state.requestScrollToItem(page.endItem) }
        checkBars(true)
    }

    @Test
    fun aShortLastChapterShowsTheBarsOnOpeningAndKeepsThemDismissedThroughRotation() {
        val restoration = StateRestorationTester(compose)

        restoration.setContent { ReadingPage(short = true) }
        compose.runOnIdle {
            assertTrue(screen.barsShown)
            screen.tapPage()
        }

        restoration.emulateSavedInstanceStateRestore()
        compose.runOnIdle { assertFalse(screen.barsShown) }
    }

    @Test
    fun aChapterOpenedAtItsEndWaitsForTheListAndStaysInFullScreenWhenAnotherChapterFollows() {
        viewer = null
        page.state.requestScrollToItem(page.endItem)
        compose.setContent { ReadingPage() }

        compose.runOnIdle {
            assertFalse(screen.barsShown)
            viewer = last.copy(listPending = true)
        }

        compose.runOnIdle {
            assertFalse(screen.barsShown)
            viewer = last.copy(nextChapter = networkChapter(1, 2), count = 2)
        }

        compose.runOnIdle { assertFalse(screen.barsShown) }
    }

    @Test
    fun theLastChapterCanBeConfirmedAfterThePageOpensAtItsEnd() {
        viewer = last.copy(listPending = true)
        page.state.requestScrollToItem(page.endItem)
        compose.setContent { ReadingPage() }

        compose.runOnIdle {
            assertFalse(screen.barsShown)
            viewer = last
        }

        compose.runOnIdle {
            assertTrue(screen.barsShown)
            screen.dismissControls()
        }

        compose.runOnIdle { page.state.requestScrollToItem(page.endItem) }
        compose.runOnIdle { assertFalse(screen.barsShown) }
    }

    @Test
    fun openingTheLastChapterAtItsDiscussionLeavesTheBarsVisibleWhenCommentsArrive() {
        page.state.requestScrollToItem(page.endItem)
        compose.setContent { ReadingPage(route = ReaderRoute.discussion(CHAPTER)) }

        compose.runOnIdle { screen.discussionTop = 1 }

        compose.runOnIdle {
            assertTrue(screen.visit.initialized)
            assertTrue(screen.barsShown)
        }
    }

    @Test
    fun reachingTheEndWithACardOrSelectionDoesNotShowBarsWhenItCloses() {
        compose.setContent { ReadingPage() }
        compose.runOnIdle { quote.openCard(KeptQuote(1, blocks[PASSAGE], QuoteRange.inBlock(PASSAGE, 0, 3))) }
        compose.runOnIdle { page.state.requestScrollToItem(page.endItem) }

        compose.runOnIdle {
            assertTrue(screen.quoteCard != null)
            assertFalse(screen.chrome.barsVisible)
            quote.closeCard()
        }

        compose.runOnIdle {
            assertFalse(screen.barsShown)
            page.state.requestScrollToItem(page.item(PASSAGE))
            quote.selectParagraph(PASSAGE)
        }

        compose.runOnIdle { page.state.requestScrollToItem(page.endItem) }
        compose.runOnIdle {
            assertTrue(quote.active)
            assertFalse(screen.chrome.barsVisible)
            quote.clear()
        }

        compose.runOnIdle { assertFalse(screen.barsShown) }
    }

    @Test
    fun theTintOfThePassageLastsThroughTheArrivalOfTheCommunityAndEndsWithTheCard() {
        compose.setContent { ReaderEffect(chapter, screen, {}) }
        compose.runOnIdle { screen = screenOf(SERVER_CHAPTER) }
        compose.runOnIdle { assertEquals(PASSAGE, focus.highlightedBlock) }

        compose.runOnIdle {
            screen.quote.openCard(KeptQuote(1, blocks[PASSAGE], QuoteRange.inBlock(PASSAGE, 0, 3)))
        }

        compose.runOnIdle { assertEquals(NO_BLOCK, focus.highlightedBlock) }
    }

    @Test
    fun aChapterOpenedFromAnotherGivesTheBarsOfThePhoneBackOnceBothAreLeft() {
        val reading = chapter.copy(preferences = ReaderSettings(theme = ReaderTheme.SEPIA, fullscreen = true))
        var opened by mutableStateOf(emptyList<Int>())
        lateinit var window: Window

        compose.setContent {
            window = LocalActivity.current!!.window
            NrSystemBars(NrBarsLook(lightBackground = false))

            for (reader in opened) key(reader) { ReaderEffect(reading, screen, {}, dark = true) }
        }

        // The chapter under the other is made again on the way back to it, as the navigation does.
        for (readers in listOf(listOf(1), listOf(2), listOf(1), emptyList())) {
            compose.runOnIdle { opened = readers }
            compose.runOnIdle {
                val insets = ViewCompat.getRootWindowInsets(window.decorView)!!
                val bars = WindowCompat.getInsetsController(window, window.decorView)

                assertEquals(readers.isEmpty(), insets.isVisible(WindowInsetsCompat.Type.statusBars()))
                assertEquals(readers.isNotEmpty(), bars.isAppearanceLightStatusBars)
            }
        }
    }
}
