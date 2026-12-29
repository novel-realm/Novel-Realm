package com.novelrealm.mobile.feature.reader.quote.creation

import android.app.Activity
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import com.novelrealm.client.model.ChapterQuoteResponse
import com.novelrealm.mobile.core.data.anchor.AnchorRepository
import com.novelrealm.mobile.core.data.anchor.FakeAnnotationAnchorApi
import com.novelrealm.mobile.core.data.passage.FakeQuoteApi
import com.novelrealm.mobile.core.data.passage.QuoteRepository
import com.novelrealm.mobile.core.data.passage.chapterQuote
import com.novelrealm.mobile.core.data.passage.quote
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteRange
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteSelectionState
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import com.novelrealm.mobile.testing.unusedApi
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val READ_MILLIS = 5_000L

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class QuotePanelTest {
    @get:Rule val screen = ScreenshotRule()

    private val api = FakeQuoteApi()
    private val anchors = AnchorRepository(FakeAnnotationAnchorApi(), UnconfinedTestDispatcher())
    private val blocks = listOf("At sunset.")
    private val words = QuoteRange.inBlock(0, 3, 9)

    private fun viewModelOf(chapterId: Long) =
        ChapterQuoteViewModel(chapterId, QuoteRepository(api, unusedApi()), anchors)

    @Test
    fun theServerIdArrivingAfterThePageBindsBothLinesAndCardToTheLinkedChapter() {
        val local = viewModelOf(0)
        val linked = viewModelOf(7)
        val chapter = mutableStateOf(QuoteChapter(0, blocks))
        lateinit var shown: QuoteSelectionState

        runBlocking { anchors.anchorsOf(7, blocks.single()) }
        api.onListInChapter = { listOf(chapterQuote(quote(1, 1, it, "sunset"), 0, blocks.single())) }

        screen.show {
            val model = if (chapter.value.id == 0L) local else linked

            QuotePanel(chapter.value, model) { selection ->
                SideEffect { shown = selection }
            }
        }

        screen.compose.runOnIdle {
            assertTrue(shown.lines.inBlock(0).isEmpty())
            chapter.value = QuoteChapter(7, blocks)
        }

        screen.compose.runOnIdle {
            assertEquals(words, shown.lines.inBlock(0).single().range)
            shown.openCard(shown.lines.inBlock(0).single())
        }

        screen.compose.runOnIdle { assertEquals("sunset", shown.keptQuotes.card?.quote?.text) }
    }

    @Test
    fun leavingTheReaderEndsTheSelection() {
        assertNull(selectionAfterClosingThePageOf(Activity()))
    }

    @Test
    fun aRotationKeepsTheSelection() {
        val rotating = object : Activity() {
            override fun isChangingConfigurations() = true
        }

        assertEquals(words, selectionAfterClosingThePageOf(rotating))
    }

    private fun selectionAfterClosingThePageOf(activity: Activity): QuoteRange? {
        val viewModel = viewModelOf(7)
        val open = mutableStateOf(true)

        screen.show {
            CompositionLocalProvider(LocalActivity provides activity) {
                if (open.value) QuotePanel(QuoteChapter(7, blocks), viewModel) {}
            }
        }

        screen.compose.runOnIdle {
            viewModel.onAction(ChapterQuoteAction.Select(words))
            open.value = false
        }

        return screen.compose.runOnIdle { viewModel.uiState.value.selection }
    }

    @Test
    fun theQuotesAreReadAgainWhenTheNetworkComesBack() {
        val reads = AtomicInteger()
        val viewModel = viewModelOf(7)
        val online = mutableStateOf(true)

        runBlocking { anchors.anchorsOf(7, blocks.single()) }
        api.onListInChapter = { emptyList<ChapterQuoteResponse>().also { reads.incrementAndGet() } }

        screen.show { QuotePanel(QuoteChapter(7, blocks), viewModel, online.value) {} }
        screen.compose.waitUntil(READ_MILLIS) { reads.get() == 1 }

        listOf(false, true).forEachIndexed { change, available ->
            screen.compose.runOnIdle { online.value = available }
            screen.compose.waitForIdle()
            screen.compose.waitUntil(READ_MILLIS) { reads.get() == 2 + change }
        }
    }
}
