package com.novelrealm.mobile.feature.reader.chapter

import android.view.Window
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.novelrealm.mobile.core.data.chaptertext.ChapterText
import com.novelrealm.mobile.core.designsystem.surface.NrBarsLook
import com.novelrealm.mobile.core.designsystem.surface.NrSystemBars
import com.novelrealm.mobile.core.preference.reader.ReaderSettings
import com.novelrealm.mobile.core.preference.reader.ReaderTheme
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
import com.novelrealm.mobile.feature.reader.swipe.ChapterSwipeState
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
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
