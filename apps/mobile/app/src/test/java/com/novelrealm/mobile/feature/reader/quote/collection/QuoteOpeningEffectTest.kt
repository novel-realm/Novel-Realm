package com.novelrealm.mobile.feature.reader.quote.collection

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.novelrealm.mobile.feature.reader.page.chapterQuotes
import com.novelrealm.mobile.feature.reader.page.place
import com.novelrealm.mobile.feature.reader.page.screenState
import com.novelrealm.mobile.feature.reader.quote.kept.KeptQuote
import com.novelrealm.mobile.feature.reader.quote.kept.OpenQuoteCard
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteRange
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val QUOTE = 6L
private const val PARAGRAPHS = 100
private const val SHOWN = 5
private const val FAR = 80

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class QuoteOpeningEffectTest {
    @get:Rule val compose = createComposeRule()

    private val blocks = List(PARAGRAPHS) { "Paragraph $it." }
    private val quotes = chapterQuotes()
    private val screen = screenState(blocks, quotes)
    private val page = screen.page
    private var openings = 0

    /** The paragraphs as the page lists them, its heading above and its end below, with the quote asked for. */
    private fun ask(owner: LifecycleOwner? = null) = compose.setContent {
        LazyColumn(Modifier.fillMaxSize(), page.state) {
            items(page.endItem + 1) { BasicText(blocks.getOrElse(it - 1) { "" }, Modifier.height(40.dp)) }
        }

        CompositionLocalProvider(LocalLifecycleOwner provides (owner ?: LocalLifecycleOwner.current)) {
            QuoteOpeningEffect(QUOTE, screen) { openings++ }
        }
    }

    private fun quoteOf(block: Int) =
        KeptQuote(QUOTE, blocks[block], QuoteRange.inBlock(block, 0, blocks[block].length))

    @Test
    fun theCardWaitsForTheChapterToHoldTheQuoteThenOpensAtItsSentence() {
        ask()

        compose.runOnIdle { assertNull(screen.quoteCard) }
        compose.runOnIdle { quotes.place(quoteOf(FAR)) }
        compose.onNodeWithText(blocks[FAR]).assertIsDisplayed()

        assertEquals(OpenQuoteCard(quoteOf(FAR)), screen.quoteCard)
        assertEquals(1, openings)
    }

    @Test
    fun aQuoteRemovedWhileTheReaderWaitsToResumeCannotReopenOrMoveThePage() {
        val owner = object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry(this)
        }

        compose.runOnIdle { owner.lifecycle.currentState = Lifecycle.State.STARTED }
        ask(owner)
        compose.runOnIdle { quotes.place(quoteOf(FAR)) }
        compose.runOnIdle { quotes.place() }
        compose.runOnIdle { owner.lifecycle.currentState = Lifecycle.State.RESUMED }

        compose.runOnIdle {
            assertNull(screen.quoteCard)
            assertEquals(0, page.state.firstVisibleItemIndex)
            assertEquals(1, openings)
        }
    }

    @Test
    fun aSentenceOnScreenOpensItsCardWithoutMovingThePage() {
        ask()

        compose.runOnIdle { quotes.place(quoteOf(SHOWN)) }
        compose.runOnIdle {
            assertEquals(OpenQuoteCard(quoteOf(SHOWN)), screen.quoteCard)
            assertEquals(0, page.state.firstVisibleItemIndex)
        }
    }

    @Test
    fun aMemberWhoReadsOnBeforeTheCardOpensKeepsTheirPage() {
        ask()

        compose.onRoot().performTouchInput { swipeUp() }

        val reading = compose.runOnIdle { page.state.firstVisibleItemIndex }

        compose.runOnIdle { quotes.place(quoteOf(FAR)) }
        compose.runOnIdle {
            assertNull(screen.quoteCard)
            assertEquals(reading, page.state.firstVisibleItemIndex)
            assertEquals(1, openings)
        }
    }
}
