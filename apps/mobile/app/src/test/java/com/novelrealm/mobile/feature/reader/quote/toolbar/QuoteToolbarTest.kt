package com.novelrealm.mobile.feature.reader.quote.toolbar

import android.content.ClipboardManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.toSize
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.anchor.AnchorRepository
import com.novelrealm.mobile.core.data.anchor.FakeAnnotationAnchorApi
import com.novelrealm.mobile.core.data.passage.FakeQuoteApi
import com.novelrealm.mobile.core.data.passage.QuoteRepository
import com.novelrealm.mobile.core.designsystem.spacing.NrReadingGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.feature.reader.quote.creation.ChapterQuoteAction
import com.novelrealm.mobile.feature.reader.quote.creation.ChapterQuoteUiState
import com.novelrealm.mobile.feature.reader.quote.creation.ChapterQuoteViewModel
import com.novelrealm.mobile.feature.reader.quote.creation.QuoteChapter
import com.novelrealm.mobile.feature.reader.quote.creation.QuotePanel
import com.novelrealm.mobile.feature.reader.quote.handles.HandleAccessibility
import com.novelrealm.mobile.feature.reader.quote.handles.SelectionViewportState
import com.novelrealm.mobile.feature.reader.quote.selection.PageGeometry
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteBoundary
import com.novelrealm.mobile.feature.reader.quote.selection.QuotePosition
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteRange
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteSelectionState
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.unusedApi
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val PARAGRAPH_LEFT = 300f
private const val PARAGRAPH_HEIGHT = 400f
private const val PIXEL = 1f
private const val ENTRANCE_MILLIS = 1_000L

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class QuoteToolbarTest {
    @get:Rule val compose = createComposeRule()

    private val context get() = RuntimeEnvironment.getApplication()
    private val cite = context.getString(R.string.reader_quote_cite_label)
    private val comment = context.getString(R.string.reader_quote_comment_label)
    private val copy = context.getString(R.string.common_copy)

    private val blocks = listOf("Je vis ses doigts.", "Quel homme est-ce là ?")
    private val uiState = mutableStateOf(ChapterQuoteUiState(selection = QuoteRange.inBlock(0, 3, 10)))
    private val asked = mutableListOf<ChapterQuoteAction>()
    private val commented = mutableListOf<Int>()
    private val viewport = SelectionViewportState(QuoteSelectionState(blocks, uiState, asked::add), LazyListState())
    private var direction by mutableStateOf(LayoutDirection.Ltr)

    @Test
    fun aPassageIsQuotedCommentedOnOrCopiedInThatOrder() {
        show()
        assertEquals(listOf(cite, comment, copy), offered())

        compose.onNodeWithText(cite).performClick()
        compose.onNodeWithText(comment).performClick()
        compose.onNodeWithText(copy).performClick()

        compose.runOnIdle {
            val clipboard = context.getSystemService(ClipboardManager::class.java)

            assertEquals(listOf(0), commented)
            assertEquals(listOf(ChapterQuoteAction.Save, ChapterQuoteAction.Cancel), asked)
            assertEquals("vis ses", clipboard.primaryClip?.getItemAt(0)?.text)
        }
    }

    @Test
    fun aPassageOverTwoParagraphsKeepsCiteAndCopyClearOfTheLastHandleWhileScrolling() {
        uiState.value = ChapterQuoteUiState(selection = QuoteRange(QuotePosition(0, 3), QuotePosition(1, 4)))
        show()

        assertEquals(listOf(cite, copy), offered())

        val page = viewport.quote.layout.geometry as LaidOutPage
        page.shift = PARAGRAPH_HEIGHT * 1.5f
        compose.mainClock.advanceTimeBy(ENTRANCE_MILLIS)

        val end = requireNotNull(viewport.handle(QuoteBoundary.END)).caret
        val clearance = with(compose.density) { (NrReadingGeometry.selectionBarDrop + NrSpace.xs).toPx() }

        assertEquals(end.bottom + clearance, actions().minOf { it.boundsInRoot.top }, PIXEL)
    }

    @Test
    fun theToolbarAndAccessibleHandlesStayWithTheirPassageInEitherLayoutDirection() {
        show()
        assertAboveThePassage()

        val start = context.getString(R.string.reader_quote_selection_start_description)
        val handle = compose.onNodeWithContentDescription(start)
        val bounds = handle.fetchSemanticsNode().boundsInRoot

        direction = LayoutDirection.Rtl
        assertAboveThePassage()
        assertEquals(bounds, handle.fetchSemanticsNode().boundsInRoot)
    }

    @Test
    fun aPassageTheServerCannotKeepYetSaysWhyUnderItsActions() {
        val unlinked = ChapterQuoteViewModel(0, QuoteRepository(FakeQuoteApi(), unusedApi()),
            AnchorRepository(FakeAnnotationAnchorApi()))

        unlinked.onAction(ChapterQuoteAction.Select(QuoteRange.inBlock(0, 3, 10)))
        compose.setContent {
            NovelRealmTheme {
                materialAppearance().QuotePanel(QuoteChapter(0, blocks), unlinked) { quote ->
                    val page = remember(quote) { SelectionViewportState(quote, LazyListState()) }

                    PageWithToolbar(page) { commented += it }
                }
            }
        }

        compose.onNodeWithText(cite).performClick()
        compose.onNodeWithText(context.getString(R.string.reader_community_off_message)).assertIsDisplayed()
    }

    @Test
    fun theArrowsMoveEitherFocusedHandleByOneWord() {
        lateinit var modes: InputModeManager
        compose.setContent {
            modes = LocalInputModeManager.current
            NovelRealmTheme { PageWithToolbar(viewport) { commented += it } }
        }

        compose.runOnIdle { modes.requestInputMode(InputMode.Keyboard) }
        compose.onNodeWithContentDescription(context.getString(R.string.reader_quote_selection_start_description))
            .performSemanticsAction(SemanticsActions.RequestFocus).performKeyInput { pressKey(Key.DirectionLeft) }
        compose.onNodeWithContentDescription(context.getString(R.string.reader_quote_selection_end_description))
            .performSemanticsAction(SemanticsActions.RequestFocus).performKeyInput { pressKey(Key.DirectionRight) }

        assertEquals(listOf(ChapterQuoteAction.Select(QuoteRange.inBlock(0, 0, 10)),
            ChapterQuoteAction.Select(QuoteRange.inBlock(0, 3, 17))), asked)
    }

    private fun show() {
        compose.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                NovelRealmTheme { PageWithToolbar(viewport) { commented += it } }
            }
        }
    }

    private fun actions() = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()

    private fun offered() = actions().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }
        .map { it.text }

    private fun assertAboveThePassage() {
        compose.mainClock.advanceTimeBy(ENTRANCE_MILLIS)

        val targets = actions().map { it.boundsInRoot }
        val start = requireNotNull(viewport.handle(QuoteBoundary.START)).caret
        val end = requireNotNull(viewport.handle(QuoteBoundary.END)).caret
        val gapAndInset = with(compose.density) { (NrSpace.xs * 2).toPx() }

        assertEquals((start.center.x + end.center.x) / 2, (targets.minOf { it.left } + targets.maxOf { it.right }) / 2,
            PIXEL)
        assertEquals(start.top - gapAndInset, targets.maxOf { it.bottom }, PIXEL)
    }
}

@Composable
private fun PageWithToolbar(viewport: SelectionViewportState, onComment: (Int) -> Unit) {
    val measurer = rememberTextMeasurer()
    val quote = viewport.quote
    quote.layout.geometry = remember(quote) { LaidOutPage(quote.blocks.map { measurer.measure(it) }) }

    Box(Modifier.fillMaxSize().onGloballyPositioned { viewport.bounds = it.boundsInRoot() }) {
        HandleAccessibility(viewport)
        QuoteToolbar(viewport, showComments = true, onComment)
    }
}

/** A page that shows its paragraphs one under the other, away from the edges of the screen. */
private class LaidOutPage(private val layouts: List<TextLayoutResult>) : PageGeometry {
    override var shift by mutableFloatStateOf(0f)
    override val shownBlocks get() = layouts.indices.filter { textBounds(it) != null }

    override fun textLayout(block: Int): TextLayoutResult = layouts[block]

    override fun textBounds(block: Int): Rect? =
        Rect(Offset(PARAGRAPH_LEFT, (block + 1) * PARAGRAPH_HEIGHT), layouts[block].size.toSize())
            .takeIf { it.bottom > shift }
}
