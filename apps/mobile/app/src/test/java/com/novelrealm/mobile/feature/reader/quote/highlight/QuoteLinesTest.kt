package com.novelrealm.mobile.feature.reader.quote.highlight

import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.unit.sp
import com.novelrealm.mobile.feature.reader.quote.kept.KeptQuote
import com.novelrealm.mobile.feature.reader.quote.kept.KeptQuotes
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteRange
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val LINE_HEIGHT = 28f / 17f
private const val WIDTH = 640

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class QuoteLinesTest {
    @get:Rule val compose = createComposeRule()
    private var kept by mutableStateOf(KeptQuotes())
    private val lines = ChapterQuoteLines { kept }

    @Test
    fun aTouchPicksTheFirstSavedQuoteEvenOnTheLastSharedLetterAndIgnoresTheBlankEndOfTheLine() {
        val text = "A blue sea and sky"
        val layout = measure(text).first()
        val small = KeptQuote(2, "sea", QuoteRange.inBlock(0, 7, 10))

        val first = KeptQuote(1, text, QuoteRange.inBlock(0, 0, text.length))

        kept = kept.withPlaced(listOf(small, first))
        assertEquals(first, lines.at(0, layout.getBoundingBox(9).center, layout))

        kept = kept.without(first.id).withQuote(first.copy(id = -1))

        assertEquals(small, lines.at(0, layout.getBoundingBox(9).center, layout))
        assertEquals(-1L, lines.at(0, layout.getBoundingBox(2).center, layout)?.id)

        kept = KeptQuotes().withPlaced(listOf(small.copy(createdAt = Instant.EPOCH.plusSeconds(1)),
            first.copy(id = 3, createdAt = Instant.EPOCH)))
        assertEquals(3L, lines.at(0, layout.getBoundingBox(8).center, layout)?.id)

        kept = KeptQuotes().withPlaced(listOf(small, first.copy(id = 3)))
        assertEquals(small, lines.at(0, layout.getBoundingBox(8).center, layout))
        assertNull(lines.at(0, Offset(layout.getLineRight(0) + 2f, layout.firstBaseline), layout))
    }

    @Test
    fun aSimpleLineIsOneRectangleAndStaleOffsetsDrawNothing() {
        val layout = measure("A blue sea").first()
        val lines = layout.underlines(listOf(2..5, 8..19), 2f, 10f)

        val top = layout.firstBaseline + 10f
        val bounds = (lines.single() as Outline.Rectangle).rect

        assertEquals(Rect(layout.getBoundingBox(2).left, top, layout.getBoundingBox(5).right, top + 2f), bounds)
    }

    @Test
    fun aMixedDirectionSelectionLeavesTheUnquotedPartOfTheRightToLeftRunAlone() {
        val text = "sea שלום sky"
        val layout = measure(text).first()
        val ink = layout.drawn(0..4)
        kept = kept.withQuote(KeptQuote(1, text.take(5), QuoteRange.inBlock(0, 0, 5)))

        val y = layout.firstBaseline + 11f
        val quoted = layout.getBoundingBox(4).center
        val gap = layout.getBoundingBox(6).center

        assertTrue(ink[quoted.x.toInt(), y.toInt()].alpha > 0f)
        assertFalse(ink[gap.x.toInt(), y.toInt()].alpha > 0f)
        assertEquals(1L, lines.at(0, quoted, layout)?.id)
        assertNull(lines.at(0, gap, layout))
    }

    @Test
    fun theLineFollowsEachJustifiedBaselineInAllReaderFonts() {
        val text = "The wind went down and the night was still. ".repeat(6).trim()

        for (layout in measure(text)) {
            val ink = layout.drawn(text.indices)

            assertTrue(layout.lineCount > 1)

            for (line in 0 until layout.lineCount) {
                val center = layout.getBoundingBox(layout.getLineStart(line)).center.x
                val baseline = layout.getLineBaseline(line)

                assertTrue(ink[center.toInt(), baseline.toInt() + 11].alpha > 0f)
                assertFalse(ink[center.toInt(), baseline.toInt() + 9].alpha > 0f)
                assertFalse(ink[center.toInt(), baseline.toInt() + 13].alpha > 0f)
            }
        }
    }

    @Test
    fun theLineRunsUnderTheTailsOfTheLettersAtEverySizeOfTheText() {
        for (layout in measure("Zigzag, jumpy quip", sizes = listOf(12, 17, 30, 34, 60))) {
            val bitmap = ImageBitmap(layout.size.width, 2 * layout.size.height)

            layout.multiParagraph.paint(Canvas(bitmap), Color.Black)

            val ink = bitmap.toPixelMap()
            val row = (layout.firstBaseline + layout.lineDrop()).toInt()

            assertTrue("${layout.layoutInput.style.fontSize}", (0 until ink.width).none { ink[it, row].alpha > 0f })
        }
    }

    private fun TextLayoutResult.drawn(range: IntRange): PixelMap {
        val bitmap = ImageBitmap(size.width, size.height + 15)
        val shapes = underlines(listOf(range), 2f, 10f)

        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bitmap), size.toSize()) {
            shapes.forEach { drawOutline(it, Color.Black) }
        }

        return bitmap.toPixelMap()
    }

    private fun measure(text: String, sizes: List<Int> = listOf(17)): List<TextLayoutResult> {
        val results = mutableListOf<TextLayoutResult>()
        compose.setContent {
            val measurer = rememberTextMeasurer()

            SideEffect {
                for (font in listOf(FontFamily.SansSerif, FontFamily.Serif, FontFamily.Monospace)) {
                    results += sizes.map { size ->
                        val style = TextStyle(fontSize = size.sp, lineHeight = (size * LINE_HEIGHT).sp,
                            fontFamily = font, textAlign = TextAlign.Justify)

                        measurer.measure(text, style, constraints = Constraints.fixedWidth(WIDTH))
                    }
                }
            }
        }

        return compose.runOnIdle { results.toList() }
    }
}
