package com.novelrealm.mobile.core.ui.attachment.quote

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import com.novelrealm.client.model.NovelQuoteCountResponse
import com.novelrealm.client.model.PageResponseQuoteResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.passage.quote
import com.novelrealm.mobile.core.data.passage.quotePage
import com.novelrealm.mobile.core.designsystem.sheetmotion.rememberSheetExit
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.attachment.drawer.AttachmentRequest
import com.novelrealm.mobile.core.ui.attachment.drawer.QuoteUse
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class QuoteDrawerTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun aLoadingFooterDoesNotFetchTheSecondPageUntilTheReaderScrolls() {
        val first = CompletableDeferred<Unit>()
        val requests = mutableListOf<Int>()
        val quotes = (1L..20L).map { quote(it, 15, 9, "Passage $it") }

        compose.setContent {
            Drawer { _, page ->
                requests += page
                first.await()
                quotePage(if (page == 0) quotes else listOf(quote(21, 15, 9, "Last")), page, 21, 2)
            }
        }

        compose.runOnIdle { first.complete(Unit) }
        compose.runOnIdle { assertEquals(listOf(0), requests) }

        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(quotes.lastIndex)

        compose.runOnIdle { assertEquals(listOf(0, 1), requests) }
    }

    @Test
    fun theParagraphsOfAQuoteFollowOneAnotherInItsRow() {
        val twoParagraphs = quote(1, 15, 9, "The train left.\n\nNobody waved.")

        compose.setContent { Drawer { _, page -> quotePage(listOf(twoParagraphs), page, 1, 1) } }

        compose.onNodeWithText("The train left. Nobody waved.").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "fr-rFR-w568dp-h96dp-land-xhdpi")
    fun quoteSearchKeepsItsHeightAboveALandscapeKeyboard() {
        compose.setContent { Drawer { _, page -> quotePage(emptyList(), page, 0, 0) } }

        compose.onNode(hasSetTextAction()).performTextInput("castle")

        val labels = RuntimeEnvironment.getApplication()
        val clear = compose.onNodeWithContentDescription(labels.getString(R.string.kit_search_clear_query_description))
            .performScrollTo().assertIsDisplayed().fetchSemanticsNode()

        assertTrue(clear.touchBoundsInRoot.height >= with(compose.density) { NrSize.touch.toPx() })
        compose.onNodeWithText("castle").assertIsDisplayed()
    }

    @Test
    fun resizingTheDrawerKeepsTheKeyboardInAnActiveSearch() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent { Drawer { _, page -> quotePage(emptyList(), page, 0, 0) } }

        val search = compose.onNode(hasSetTextAction())
        search.assertIsNotFocused().performTextInput("Mai")
        search.assertIsFocused()

        restoration.emulateSavedInstanceStateRestore()

        search.assertIsFocused().performTextInput("s")
        compose.onNodeWithText("Mais").assertIsDisplayed()
    }

    @Test
    fun restoringTheOpenFilterLoadsTheNovelsAndRepeatsTheSelectedSearch() {
        val restoration = StateRestorationTester(compose)
        val queries = mutableListOf<QuoteSelection>()
        val labels = RuntimeEnvironment.getApplication()

        restoration.setContent {
            Drawer { selection, page ->
                queries += selection
                quotePage(emptyList(), page, 0, 0)
            }
        }

        compose.onNode(hasSetTextAction()).performTextInput("castle")
        compose.onNodeWithContentDescription(labels.getString(R.string.ui_attachment_quote_filter_description))
            .performClick()
        compose.onNodeWithText("Dracula").performClick()
        compose.runOnIdle { queries.clear() }

        restoration.emulateSavedInstanceStateRestore()

        compose.onNodeWithText("Dracula").assertIsDisplayed()
        compose.runOnIdle { assertEquals(listOf(QuoteSelection("castle", setOf(15L))), queries) }
    }

    @Test
    @Config(qualifiers = "+fr")
    fun aQuoteOfYesterdayWritesItsDayInSmallLettersAfterTheChapter() {
        val kept = quote(1, 15, 9, "Le train a quitté la gare.").copy(novelTitle = "Dracula",
            createdAt = Instant.now().minus(1, ChronoUnit.DAYS).toString())

        compose.setContent { Drawer { _, page -> quotePage(listOf(kept), page, 1, 1) } }

        compose.onNodeWithText("Dracula · ch. 1 · hier").assertIsDisplayed()
    }

    @Composable
    private fun Drawer(page: suspend (QuoteSelection, Int) -> PageResponseQuoteResponse) = NovelRealmTheme {
        val drawer = rememberQuoteDrawerState(QuoteReads({ selection, number ->
            ApiResult.Success(page(selection, number))
        }, { ApiResult.Success(listOf(NovelQuoteCountResponse(3, 15, null, "Dracula"))) }, { emptyFlow() }))

        QuoteDrawer(drawer, AttachmentRequest.Quotes(QuoteUse.OPEN) {}, rememberSheetExit {})
    }
}
