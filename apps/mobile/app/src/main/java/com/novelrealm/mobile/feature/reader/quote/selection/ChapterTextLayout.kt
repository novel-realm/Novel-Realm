package com.novelrealm.mobile.feature.reader.quote.selection

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.ResolvedTextDirection

/**
 * Where the page shows the text of its paragraphs. Places are in the coordinates of the chapter: those of the window,
 * moved by how far the page has scrolled, so that a place in the text keeps its value while the page scrolls.
 */
internal interface PageGeometry {
    /** How far the page has scrolled, in pixels from an origin of its own: a chapter place minus it is a window one. */
    val shift: Float

    /** The paragraphs the page lays out on screen, in order. */
    val shownBlocks: List<Int>

    /** The layout of the text of [block], as the page draws it, or null before the page knows its width. */
    fun textLayout(block: Int): TextLayoutResult?

    /** The bounds of the text of [block], or null when the page does not lay it out on screen. */
    fun textBounds(block: Int): Rect?
}

/** Whether a paragraph of [range] is on screen. */
internal fun PageGeometry.shows(range: QuoteRange): Boolean =
    shownBlocks.any { it in range.start.block..range.end.block }

internal class ParagraphLayout(private val index: Int, private val chapter: ChapterTextLayout) {
    val textLayout: TextLayoutResult? get() = chapter.geometry?.textLayout(index)

    /** The bounds of the text, or [Rect.Zero] while the page does not lay it out on screen. */
    val bounds: Rect get() = chapter.geometry?.textBounds(index) ?: Rect.Zero

    /** Whether the page lays the paragraph out on screen, the only place where its text has bounds. */
    val shown: Boolean get() = chapter.geometry?.textBounds(index) != null

    fun offsetAt(point: Offset): Int? = textLayout?.let { layout ->
        val bounds = bounds

        when {
            point.y < bounds.top -> 0
            point.y >= bounds.bottom -> layout.layoutInput.text.length
            else -> layout.getOffsetForPosition(layout.measured(point - bounds.topLeft))
        }
    }

    fun caret(offset: Int, boundary: QuoteBoundary): Rect? = textLayout?.takeIf { shown }?.let { layout ->
        val previous = (offset - 1).coerceAtLeast(0)
        val line = layout.getLineForOffset(previous)
        val caret = if (boundary == QuoteBoundary.END && layout.getLineForOffset(offset) != line) {
            val rtl = layout.getBidiRunDirection(previous) == ResolvedTextDirection.Rtl
            val x = if (rtl) layout.getLineLeft(line) else layout.getLineRight(line)
            Rect(x, layout.getLineTop(line), x, layout.getLineBottom(line))
        } else {
            layout.drawnCaret(offset)
        }

        caret.translate(bounds.topLeft)
    }
}

/**
 * The text of the chapter as the selection sees it: a layout per paragraph, which the page measures on demand, and the
 * bounds of the paragraphs the page shows. A paragraph off screen has no bounds, and the selection reads its range from
 * its own model, never from the paragraph.
 */
internal class ChapterTextLayout(blockCount: Int) {
    /** Set by the page that shows the chapter. */
    var geometry: PageGeometry? = null

    val paragraphs = List(blockCount) { ParagraphLayout(it, this) }

    /** How far the page has scrolled, as [PageGeometry.shift] says; nothing before a page shows the chapter. */
    val shift: Float get() = geometry?.shift ?: 0f

    fun wordAt(index: Int, local: Offset): QuoteRange? {
        val layout = paragraphs[index].textLayout ?: return null
        val text = layout.layoutInput.text.text
        val touched = layout.measured(local)
        val insertion = layout.getOffsetForPosition(touched).coerceIn(0, text.length)
        val previous = if (insertion > 0) text.offsetByCodePoints(insertion, -1) else 0
        val tapped = if (insertion > 0 && layout.getBoundingBox(previous).contains(touched)) previous else insertion
        val character = (tapped until text.length).firstOrNull { !text[it].isWhitespace() }
            ?: text.indexOfLast { !it.isWhitespace() }

        return if (character < 0) null else {
            val word = layout.getWordBoundary(character)
            QuoteRange.inBlock(index, word.min, maxOf(word.max, text.offsetByCodePoints(character, 1)))
        }
    }

    fun wordEdge(point: QuotePosition, boundary: QuoteBoundary): QuotePosition {
        val layout = paragraphs[point.block].textLayout ?: return point
        val text = layout.layoutInput.text.text
        val index = if (boundary == QuoteBoundary.END && point.offset > 0) {
            text.offsetByCodePoints(point.offset, -1)
        } else point.offset

        return if (index in text.indices && !text[index].isWhitespace()) {
            val word = layout.getWordBoundary(index)
            point.copy(offset = if (boundary == QuoteBoundary.START) word.min else word.max)
        } else point
    }

    fun positionAt(point: Offset): QuotePosition? {
        val index = nearestParagraph(point.y) ?: return null

        return paragraphs[index].offsetAt(point)?.let { QuotePosition(index, it) }
    }

    /** The paragraph on screen nearest to [y]: dragged into the heading or the discussion, the first or the last. */
    fun nearestParagraph(y: Float): Int? = geometry?.shownBlocks?.minByOrNull { index ->
        val bounds = paragraphs[index].bounds

        when {
            y < bounds.top -> bounds.top - y
            y > bounds.bottom -> y - bounds.bottom
            else -> 0f
        }
    }

    /** The paragraph whose text lies under [point], and the point in that text. */
    fun paragraphUnder(point: Offset): Pair<Int, Offset>? = geometry?.shownBlocks?.firstNotNullOfOrNull { index ->
        paragraphs[index].bounds.takeIf { it.contains(point) }?.let { index to point - it.topLeft }
    }

    fun caret(point: QuotePosition, boundary: QuoteBoundary): Rect? =
        paragraphs.getOrNull(point.block)?.caret(point.offset, boundary)
}
