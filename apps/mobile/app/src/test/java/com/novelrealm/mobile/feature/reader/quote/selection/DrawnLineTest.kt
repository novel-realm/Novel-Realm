package com.novelrealm.mobile.feature.reader.quote.selection

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextPainter
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import com.novelrealm.mobile.feature.reader.quote.highlight.selectedLine
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val WIDTH = 420

/** The blank a letter keeps on each side of its ink. */
private const val BEARING = 3f

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class DrawnLineTest {
    @get:Rule val compose = createComposeRule()

    private val sentence = "The wind went down and the night was still and then the old sea fell back to its long sleep"
    private val hebrew = "הרוח שככה והלילה היה שקט ואז חזר הים הישן אל שנתו הארוכה עד אור הבוקר והספינה עמדה"
    private lateinit var measurer: TextMeasurer

    @Before
    fun setUp() {
        compose.setContent { measurer = rememberTextMeasurer() }
        compose.waitForIdle()
    }

    @Test
    fun everyWordOfAJustifiedTextIsCoveredWhereItIsDrawnInAllReaderFonts() {
        for (font in listOf(FontFamily.SansSerif, FontFamily.Serif, FontFamily.Monospace)) {
            for (text in listOf(sentence, hebrew)) {
                val layout = measure(AnnotatedString(text), font)

                assertTrue(layout.lineCount > 2)

                for (word in words(text)) {
                    val covered = layout.selectedLine(layout.getLineForOffset(word.first), word)!!.getBounds()
                    val drawn = inkOf(word, text, font)

                    assertEquals(drawn.left, covered.left, BEARING)
                    assertEquals(drawn.right, covered.right, BEARING)
                }
            }
        }
    }

    @Test
    fun aTouchFindsTheLetterUnderTheInkAndTheHandlesStandOnTheSidesOfEachWord() {
        val layout = measure(AnnotatedString(sentence), FontFamily.Serif)
        val chapter = ChapterTextLayout(1).apply { geometry = OneParagraph(layout) }

        for (word in words(sentence)) {
            val drawn = inkOf(word, sentence, FontFamily.Serif)
            val range = QuoteRange.inBlock(0, word.first, word.last + 1)

            assertTrue(requireNotNull(chapter.characterAt(0, drawn.center)) in word)
            assertEquals(range.start, chapter.positionAt(drawn.centerLeft))
            assertEquals(range.end, chapter.positionAt(drawn.centerRight))
            assertEquals(drawn.left, chapter.caret(range.start, QuoteBoundary.START)!!.left, BEARING)
            assertEquals(drawn.right, chapter.caret(range.end, QuoteBoundary.END)!!.left, BEARING)
        }
    }

    @Test
    fun aPressPastTheLineEndStaysOnItsLastVisibleCharacter() {
        val layout = measure(AnnotatedString(sentence), FontFamily.Serif)
        val chapter = ChapterTextLayout(1).apply { geometry = OneParagraph(layout) }

        for (line in 0 until layout.lineCount) {
            val beyond = Offset(layout.getLineRight(line) + BEARING, layout.getLineTop(line) + BEARING)

            assertEquals(layout.getLineEnd(line, visibleEnd = true) - 1, chapter.characterAt(0, beyond))
        }
    }

    private fun words(text: String): List<IntRange> = Regex("\\S+").findAll(text).map { it.range }.toList()

    private fun measure(text: AnnotatedString, font: FontFamily): TextLayoutResult {
        val style = TextStyle(Color.Transparent, fontSize = 24.sp, lineHeight = 38.sp, fontFamily = font,
            textAlign = TextAlign.Justify)

        return measurer.measure(text, style, constraints = Constraints.fixedWidth(WIDTH))
    }

    /** The box of what Android draws of [word], the only one of [text] that is not transparent. */
    private fun inkOf(word: IntRange, text: String, font: FontFamily): Rect {
        val black = AnnotatedString.Range(SpanStyle(Color.Black), word.first, word.last + 1)
        val layout = measure(AnnotatedString(text, listOf(black)), font)
        val bitmap = ImageBitmap(layout.size.width, layout.size.height)

        TextPainter.paint(Canvas(bitmap), layout)

        val pixels = bitmap.toPixelMap()
        val inked = (0 until pixels.width * pixels.height)
            .filter { pixels[it % pixels.width, it / pixels.width].alpha > 0.5f }
        val columns = inked.map { it % pixels.width }
        val rows = inked.map { it / pixels.width }

        return Rect(columns.min().toFloat(), rows.min().toFloat(), columns.max() + 1f, rows.max() + 1f)
    }
}

/** A page of one paragraph, in the corner of the window. */
private class OneParagraph(private val layout: TextLayoutResult) : PageGeometry {
    override val shift = 0f
    override val shownBlocks = listOf(0)

    override fun textLayout(block: Int): TextLayoutResult = layout

    override fun textBounds(block: Int): Rect = Rect(Offset.Zero, layout.size.toSize())
}
