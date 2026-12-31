package com.novelrealm.mobile.feature.reader.quote.collection

import androidx.activity.addCallback
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.chaptertext.ChapterText
import com.novelrealm.mobile.core.data.chaptertext.CommunityLink
import com.novelrealm.mobile.core.data.communitybook.quotedChapter
import com.novelrealm.mobile.core.data.passage.FakeQuoteApi
import com.novelrealm.mobile.core.data.passage.QuoteRepository
import com.novelrealm.mobile.core.data.passage.chapterQuote
import com.novelrealm.mobile.core.data.passage.quote
import com.novelrealm.mobile.core.data.passage.quoteAnchor
import com.novelrealm.mobile.core.data.passage.quotePage
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.preference.reader.ReaderSettings
import com.novelrealm.mobile.core.ui.attachment.drawer.AttachmentPanel
import com.novelrealm.mobile.core.ui.attachment.drawer.AttachmentRequest
import com.novelrealm.mobile.core.ui.attachment.quote.QuoteDrawer
import com.novelrealm.mobile.core.ui.attachment.quote.QuoteReads
import com.novelrealm.mobile.core.ui.attachment.quote.rememberQuoteDrawerState
import com.novelrealm.mobile.feature.reader.chapter.ReaderAction
import com.novelrealm.mobile.feature.reader.chapter.ReaderContent
import com.novelrealm.mobile.feature.reader.chapter.ReaderRoute
import com.novelrealm.mobile.feature.reader.chapter.ReaderUiState
import com.novelrealm.mobile.feature.reader.chapter.provideThePanels
import com.novelrealm.mobile.feature.reader.chapter.readerNavigation
import com.novelrealm.mobile.feature.reader.page.Community
import com.novelrealm.mobile.feature.reader.page.chapterQuotes
import com.novelrealm.mobile.feature.reader.page.place
import com.novelrealm.mobile.feature.reader.page.screenState
import com.novelrealm.mobile.feature.reader.quote.kept.KeptQuote
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteRange
import com.novelrealm.mobile.feature.reader.session.ChapterCommunity
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val CHAPTER = 12L
private const val SERVER_NOVEL = 7L
private const val SERVER_CHAPTER = 512L
private const val HELD = 3L
private const val ELSEWHERE = 4L
private const val DRAWER = "A drawer with one quote"
private const val QUOTED = "The tide was rising."
private const val UNQUOTED = "Nobody on the quay looked up."
private const val TEXT = "$QUOTED\n$UNQUOTED"

/** The way from the menu of the reader to a quote picked in the drawer. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class QuoteCollectionPanelTest {
    @get:Rule val screenshots = ScreenshotRule()

    private val compose get() = screenshots.compose
    private val quotes = FakeQuoteApi()
    private val row = quote(HELD, SERVER_NOVEL, SERVER_CHAPTER, QUOTED)
    private val actions = mutableListOf<ReaderAction>()

    // Without the reactions of the text, a tap does not wait for the double tap that opens them.
    private val reading = ReaderUiState(
        route = ReaderRoute(CHAPTER),
        preferences = ReaderSettings.DEFAULT.copy(inTextReactions = false),
        isLoading = false,
        chapter = ChapterText(CHAPTER, 1, CHAPTER.toDouble(), "The north pass", TEXT),
        community = ChapterCommunity(Community.READY, CommunityLink(SERVER_CHAPTER, CHAPTER, SERVER_NOVEL)),
    )

    private fun showReader(panel: AttachmentPanel) {
        val anchors = screenshots.provideThePanels(SERVER_CHAPTER, quotes)

        runBlocking { anchors.anchorsOf(SERVER_CHAPTER, TEXT) }
        quotes.onListInChapter = { listOf(chapterQuote(row, 0, QUOTED)) }

        screenshots.show { ReaderContent(reading, readerNavigation(panel), actions::add) }
    }

    private fun openDrawer() {
        compose.onNodeWithText(UNQUOTED).performClick()
        compose.onNodeWithContentDescription(text(R.string.reader_bar_more_options_description)).performClick()
        compose.onNodeWithText(text(R.string.ui_attachment_quotes_title)).performClick()
    }

    private fun pick(quoteId: Long) {
        showReader { request, _ ->
            if (request is AttachmentRequest.Quotes) BasicText(DRAWER, Modifier.clickable {
                request.pick(quote(quoteId, SERVER_NOVEL, SERVER_CHAPTER))
            })
        }

        openDrawer()
        compose.onNodeWithText(DRAWER).assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.reader_bar_more_options_description)).assertDoesNotExist()

        compose.onNodeWithText(DRAWER).performClick()
        compose.onNodeWithText(DRAWER).assertDoesNotExist()
    }

    private fun text(id: Int) = compose.activity.getString(id)

    @Test
    fun aRemovalStaysOutOfTheDrawerUnlessTheQuoteReturnsToThePage() {
        quotes.onDelete = { throw IOException("Offline") }

        showReader { request, exit ->
            val drawer = rememberQuoteDrawerState(QuoteReads({ _, _ ->
                ApiResult.Success(quotePage(listOf(row), totalElements = 1, totalPages = 1))
            }, { ApiResult.Success(emptyList()) }, { emptyFlow() }))

            QuoteDrawer(drawer, request as AttachmentRequest.Quotes, exit)
        }

        val paragraph = compose.onNodeWithText(QUOTED).fetchSemanticsNode()
        val open = compose.activity.getString(R.string.reader_quote_open_action, QUOTED)

        compose.runOnIdle { paragraph.config[SemanticsActions.CustomActions].single { it.label == open }.action() }
        compose.onNodeWithText(text(R.string.common_delete)).performClick()
        openDrawer()

        compose.onAllNodesWithText(QUOTED).assertCountEquals(1)
        compose.onNodeWithText(text(R.string.ui_attachment_quotes_empty)).assertIsDisplayed()

        compose.mainClock.advanceTimeBy(6_000)
        compose.onNodeWithText(text(R.string.ui_attachment_quotes_empty)).assertDoesNotExist()
        compose.onAllNodesWithText(QUOTED).assertCountEquals(2)
    }

    @Test
    fun aRemovalTheServerConfirmsStaysOutOfTheOpenDrawer() {
        val held = chapterQuotes()
        val screen = screenState(listOf(QUOTED), held)
        val lookup = QuoteCollectionViewModel(QuoteRepository(quotes))
        var excluded = emptySet<Long>()

        held.place(KeptQuote(HELD, QUOTED, QuoteRange.inBlock(0, 0, QUOTED.length)))
        held.value = held.value.run { copy(keptQuotes = keptQuotes.without(HELD)) }
        screen.chrome.openQuotes()

        screenshots.show {
            QuoteCollectionPanel(screen, { request, _ ->
                excluded = (request as AttachmentRequest.Quotes).excluded
            }, actions::add, lookup)
        }

        compose.runOnIdle { held.place() }
        compose.runOnIdle { assertEquals(setOf(HELD), excluded) }
    }

    @Test
    fun aQuoteOfTheChapterReadOpensInIt() {
        pick(HELD)

        assertTrue(ReaderAction.OpenQuote(HELD) in actions)
    }

    @Test
    fun backWhileLocatingAQuoteCancelsTheJumpAndKeepsTheChapter() {
        val answer = CompletableDeferred<Unit>()
        val dispatcher = compose.activity.onBackPressedDispatcher
        val anchor = quoteAnchor(chapterId = 9, blockIndex = 4, textHash = "a1b2")
        var left = false

        quotes.onAnchor = {
            answer.await()
            anchor
        }

        dispatcher.addCallback { left = true }
        pick(ELSEWHERE)

        dispatcher.onBackPressed()
        answer.complete(Unit)
        compose.waitForIdle()

        assertFalse(left)
        assertFalse(actions.any { it is ReaderAction.OpenChapter })
    }

    @Test
    fun aQuoteOfAnotherChapterOpensThatChapterAtItsPassage() {
        val anchor = quoteAnchor(chapterId = 9, blockIndex = 4, textHash = "a1b2")

        quotes.onAnchor = { anchor }
        pick(ELSEWHERE)

        assertTrue(ReaderAction.OpenChapter(anchor.quotedChapter(ELSEWHERE)) in actions)
    }
}
