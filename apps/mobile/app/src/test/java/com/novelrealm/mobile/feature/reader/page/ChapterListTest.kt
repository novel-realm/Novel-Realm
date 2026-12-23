package com.novelrealm.mobile.feature.reader.page

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novelrealm.mobile.core.data.chapter.ChapterPosition
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

private const val INSET = 16
private const val GAP = 24
private const val BLOCK = 2
private const val OFFSET_SCALE = 10_000L
private const val INTO_DISCUSSION = 700

/** A position is a paragraph and a share of its height: it opens the same place on a screen of another width. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class ChapterListTest {
    @get:Rule val compose = createComposeRule()

    private val blocks = (1..8).map { index ->
        "Paragraph $index. " + "The tide rose over the quays while the lanterns of the tower went out. ".repeat(4)
    }

    private var width by mutableStateOf(300.dp)
    private var page by mutableStateOf(ChapterList(LazyListState(), blocks))

    @Test
    fun aPositionReadOnOneWidthOpensTheSameShareOfTheSameParagraphOnAnother() {
        compose.setContent { ChapterColumn(page, width) }

        val wideHeight = compose.runOnIdle { page.textLayout(BLOCK)!!.size.height }
        val below = wideHeight / 3

        compose.runOnIdle { page.state.requestScrollToItem(page.item(BLOCK), GAP + below) }

        val read = compose.runOnIdle { page.position() }

        assertEquals(ChapterPosition(BLOCK.toLong(), below * OFFSET_SCALE / wideHeight), read)

        width = 200.dp
        page = ChapterList(LazyListState(), blocks)

        val narrowHeight = compose.runOnIdle { page.textLayout(BLOCK)!!.size.height }

        compose.runOnIdle { page.requestScrollTo(read) }

        val restored = compose.runOnIdle { page.position() }

        // Restored to the pixel of the narrower paragraph: within one pixel's share of its height.
        assertNotEquals(wideHeight, narrowHeight)
        assertEquals(read.block, restored.block)
        assertTrue(abs(restored.blockOffset - read.blockOffset) <= OFFSET_SCALE / narrowHeight + 1)
    }

    @Test
    fun theStartOfTheChapterReadsAsTheStartAndOpensOnTheHeading() {
        compose.setContent { ChapterColumn(page, width) }

        assertEquals(ChapterPosition.START, compose.runOnIdle { page.position() })
        assertEquals(0 to 0, compose.runOnIdle { page.target(ChapterPosition.START) })
    }

    @Test
    fun theEndOfTheChapterAtTheTopReadsAsTheEndOfItsLastParagraph() {
        compose.setContent { ChapterColumn(page, width) }
        compose.runOnIdle { page.state.requestScrollToItem(page.endItem) }

        val end = compose.runOnIdle { page.position() }

        assertEquals(ChapterPosition(blocks.lastIndex.toLong(), OFFSET_SCALE - 1), end)
    }

    /** The first item on screen and how far down it the screen starts, once the page left at [index] shows again. */
    private fun shownAgain(index: Int, offset: Int): Pair<Int, Int> {
        val saver = ChapterList.saver(blocks)

        page.visit.initialized = true
        compose.setContent { ChapterColumn(page, width) }
        compose.runOnIdle { page.state.requestScrollToItem(index, offset) }

        val saved = compose.runOnIdle { with(saver) { SaverScope { true }.save(page) }!! }

        compose.runOnIdle { page = saver.restore(saved)!! }
        compose.runOnIdle { page.requestScrollTo(page.visit.kept) }

        return compose.runOnIdle { page.state.firstVisibleItemIndex to page.state.firstVisibleItemScrollOffset }
    }

    @Test
    fun aPageLeftInItsDiscussionShowsTheSameCommentAgain() {
        assertEquals(page.endItem to INTO_DISCUSSION, shownAgain(page.endItem, INTO_DISCUSSION))
    }

    @Test
    fun aPageLeftInItsTextShowsTheSameLineAgain() {
        assertEquals(page.item(BLOCK) to GAP, shownAgain(page.item(BLOCK), GAP + 1))
    }
}

/** The chapter's list as the reader's page lays it out: the heading, the paragraphs under their gaps, the end. */
@Composable
private fun ChapterColumn(page: ChapterList, width: Dp) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val style = TextStyle(fontSize = 18.sp, lineHeight = 28.sp)

    SideEffect {
        page.type = PageType(measurer, style, INSET, GAP, with(density) { 28.sp.toPx() }, IntSize.Zero)
    }

    LazyColumn(Modifier.width(width).height(400.dp), state = page.state) {
        item { Box(Modifier.fillMaxWidth().height(120.dp)) }
        items(page.blocks.size) { index ->
            Column(Modifier.fillMaxWidth().padding(horizontal = with(density) { INSET.toDp() })) {
                if (index > 0) Spacer(Modifier.height(with(density) { GAP.toDp() }))
                BasicText(page.blocks[index], style = style)
            }
        }

        item { Box(Modifier.fillMaxWidth().height(2000.dp)) }
    }
}
