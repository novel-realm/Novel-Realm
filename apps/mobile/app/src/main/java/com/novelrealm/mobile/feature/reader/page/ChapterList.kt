package com.novelrealm.mobile.feature.reader.page

import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toSize
import com.novelrealm.mobile.core.data.chapter.ChapterPosition
import com.novelrealm.mobile.core.data.chapter.ChapterPosition.Companion.OFFSET_SCALE
import com.novelrealm.mobile.core.ui.readertext.ChapterHeights
import com.novelrealm.mobile.core.ui.readertext.ChapterOffsets
import com.novelrealm.mobile.core.ui.readertext.TextAnchor
import com.novelrealm.mobile.core.ui.readertext.chapterHeights
import com.novelrealm.mobile.feature.reader.quote.selection.PageGeometry
import kotlin.math.roundToInt

/** The items before the first paragraph: the heading of the chapter. */
internal const val HEADING_ITEMS = 1

private const val FULL_PERCENT = 100

private const val LAST_OFFSET = OFFSET_SCALE - 1

private const val KEPT_BLOCK = "block"
private const val KEPT_OFFSET = "offset"
private const val KEPT_BELOW = "below"
private const val KEPT_WIDTH = "width"
private const val KEPT_HEIGHT = "height"
private const val KEPT_SHIFT = "shift"

/**
 * The type of the page, which lays its paragraphs out: [measurer] measures them as `BasicText` draws them, with
 * [style], between margins of [inset] pixels, each paragraph but the first under a gap of [gap] pixels. [estimate] is
 * the size of the list before it is first laid out, from the window and its insets.
 */
internal data class PageType(
    val measurer: TextMeasurer,
    val style: TextStyle,
    val inset: Int,
    val gap: Int,
    val lineHeight: Float,
    val estimate: IntSize,
)

/**
 * The chapter as its list shows it: the heading at item 0, one item per paragraph, then the end of the chapter with
 * its discussion. The first frame composes the paragraphs on screen only. Where each paragraph is comes from the list,
 * and its text is laid out on demand with the page's [PageType], as `BasicText` lays it out: a paragraph never
 * composed still has a layout, so that the page opens on any line of the chapter in its first frame.
 *
 * Places of the selection are in the coordinates of the chapter, the window's moved by [shift]: the list keeps no
 * scroll offset of its own, so the shift adds up how far the items seen in two successive layouts moved.
 */
@Stable
class ChapterList internal constructor(
    val state: LazyListState,
    val blocks: List<String>,
    internal val visit: ReaderPageVisit = ReaderPageVisit(),
) : PageGeometry {

    val offsets = ChapterOffsets(blocks)

    internal var type by mutableStateOf<PageType?>(null)

    private var originalLine: PageOpening.Kept? = null

    /** Keep measuring from the original line until the list moves away from the last placement. */
    internal fun reflow(next: PageType) {
        if (type == next) return

        val previous = originalLine?.takeIf {
            target(it) == (state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset)
        }
        val place = previous ?: if (type == null) null else kept()

        type = next
        originalLine = place

        if (place != null) requestScrollTo(place)
    }

    /** Whether the page took its opening place: a list restored after a rotation takes it again. */
    internal var placed = false

    /** The bounds of the list in the window. */
    internal var viewport by mutableStateOf(Rect.Zero)

    /** The list as last placed, which turns a touch in it into a point of the window. */
    internal var coordinates: LayoutCoordinates? = null

    private val listSize: IntSize by derivedStateOf { state.layoutInfo.viewportSize }
    private val layouts = arrayOfNulls<TextLayoutResult>(blocks.size)
    private var lastItems: List<LazyListItemInfo> = emptyList()
    private var scrolled = 0f
    private var ending: Pair<Any, Long>? = null

    val endItem: Int get() = blocks.size + HEADING_ITEMS

    fun item(block: Int): Int = block + HEADING_ITEMS

    /** The size of the list: as laid out, or as estimated before. */
    private val size: IntSize
        get() = listSize.takeIf { it.width > 0 && it.height > 0 } ?: type?.estimate ?: IntSize.Zero

    private val textWidth: Int get() = (size.width - 2 * (type?.inset ?: 0)).coerceAtLeast(1)

    internal val lineSize get() = IntSize(textWidth, type?.lineHeight?.roundToInt() ?: 0)

    internal fun gapAbove(block: Int): Int = if (block > 0) type?.gap ?: 0 else 0

    override val shift: Float
        get() {
            val items = state.layoutInfo.visibleItemsInfo

            if (items !== lastItems) {
                val common = items.firstNotNullOfOrNull { item ->
                    lastItems.firstOrNull { it.index == item.index }?.let { it.offset - item.offset }
                }

                common?.let { scrolled += it }
                lastItems = items
            }

            return scrolled
        }

    override val shownBlocks: List<Int>
        get() = state.layoutInfo.visibleItemsInfo.mapNotNull { info ->
            (info.index - HEADING_ITEMS).takeIf { it in blocks.indices }
        }

    override fun textLayout(block: Int): TextLayoutResult? {
        val type = type?.takeIf { block in blocks.indices } ?: return null
        val width = textWidth
        val cached = layouts[block]?.takeIf {
            it.layoutInput.style == type.style && it.layoutInput.constraints.maxWidth == width
        }

        return cached ?: type.measurer.measure(blocks[block], type.style, constraints = Constraints.fixedWidth(width))
            .also { layouts[block] = it }
    }

    override fun textBounds(block: Int): Rect? {
        val info = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == item(block) }
        val layout = info?.let { textLayout(block) } ?: return null
        val origin = Offset(viewport.left + (type?.inset ?: 0), viewport.top + info.offset + gapAbove(block) + shift)

        return Rect(origin, layout.size.toSize())
    }

    /**
     * The first line on screen, or null while the heading shows: the page then shows the chapter from its top. Under
     * the text of a paragraph, its marks lead to the next paragraph.
     */
    internal fun topAnchor(): TextAnchor? {
        val first = state.layoutInfo.visibleItemsInfo.firstOrNull()
            ?.takeIf { it.index >= HEADING_ITEMS && blocks.isNotEmpty() } ?: return null
        val block = (first.index - HEADING_ITEMS).coerceAtMost(blocks.lastIndex)
        val y = -first.offset - gapAbove(block).toFloat()
        val layout = textLayout(block)

        return when {
            first.index >= endItem -> TextAnchor(blocks.lastIndex, blocks.last().length)
            layout == null || y <= 0f -> TextAnchor(block, 0)
            y < layout.size.height -> TextAnchor(block, layout.getLineStart(layout.getLineForVerticalPosition(y)))
            block < blocks.lastIndex -> TextAnchor(block + 1, 0)
            else -> TextAnchor(block, blocks[block].length)
        }
    }

    /**
     * The characters above the first line on screen once the end of the text reaches the bottom of the screen: a
     * percentage is a share of them, so that it runs to 100 as the end of the text comes into view, as the share of
     * the page scrolled used to.
     */
    private fun charactersAtEnd(): Long {
        val type = type ?: return offsets.total
        val key = Triple(type, textWidth, size.height)

        return ending?.takeIf { it.first == key }?.second
            ?: heights(type).charactersAtEnd(size.height.toFloat()).also { ending = key to it }
    }

    private fun heights(type: PageType): ChapterHeights =
        chapterHeights(blocks, type.lineHeight, ::gapAbove, ::textLayout)

    /** The share of the text read, from the first line on screen; 100 once the end of the text shows. */
    val percent: Int by derivedStateOf {
        val layout = state.layoutInfo
        val items = layout.visibleItemsInfo

        when {
            items.isEmpty() -> UNMEASURED_PERCENT
            items.any { it.index == endItem && it.offset < layout.viewportEndOffset } -> FULL_PERCENT
            else -> percentOf(topAnchor())
        }
    }

    /** Whether the heading and the end of the text show together, which leaves nothing to scroll in between. */
    internal val whole: Boolean get() = percent == FULL_PERCENT && topAnchor() == null

    /**
     * Where the reader is, as the phone keeps it: the paragraph at the top of the screen and how far down it the
     * screen starts, as a share of its height, which holds on a screen of another width. The start of the chapter
     * while its heading shows, and the end of its last paragraph once the end of the chapter reaches the top.
     */
    internal fun position(): ChapterPosition {
        val first = state.layoutInfo.visibleItemsInfo.firstOrNull()
        val block = first?.let { it.index - HEADING_ITEMS }?.takeIf { it >= 0 && blocks.isNotEmpty() }
        val height = block?.takeIf { it in blocks.indices }?.let { textLayout(it)?.size?.height }?.takeIf { it > 0 }

        return when {
            first == null || block == null -> ChapterPosition.START
            first.index >= endItem -> ChapterPosition(blocks.lastIndex.toLong(), LAST_OFFSET)
            height == null -> ChapterPosition(block.toLong(), 0)
            else -> {
                val below = (-first.offset - gapAbove(block)).coerceAtLeast(0)

                ChapterPosition(block.toLong(), (below * OFFSET_SCALE / height).coerceIn(0, LAST_OFFSET))
            }
        }
    }

    private fun percentOf(anchor: TextAnchor?): Int {
        val end = charactersAtEnd()

        return when {
            anchor == null -> 0
            end <= 0L -> FULL_PERCENT
            else -> (offsets.before(anchor) * FULL_PERCENT / end).toInt().coerceIn(0, FULL_PERCENT - 1)
        }
    }

    /** The place of the text that the reading percentage [percent] names. */
    internal fun anchorAt(percent: Int): TextAnchor =
        offsets.anchorAt(charactersAtEnd() * percent.coerceIn(0, FULL_PERCENT) / FULL_PERCENT)

    /**
     * The item and its scroll offset that bring the line of [anchor] to the top of the list, or the heading for null.
     */
    internal fun target(anchor: TextAnchor?): Pair<Int, Int> {
        if (anchor == null || blocks.isEmpty()) return 0 to 0

        val block = anchor.block.coerceIn(blocks.indices)
        val layout = textLayout(block)
        val top = layout?.getLineTop(layout.getLineForOffset(anchor.offset.coerceIn(0, blocks[block].length))) ?: 0f

        return item(block) to (gapAbove(block) + top).roundToInt()
    }

    companion object {
        internal fun saver(blocks: List<String>): Saver<ChapterList, Any> = mapSaver(
            save = { page ->
                if (!page.visit.initialized) return@mapSaver emptyMap()

                val place = page.kept()

                mapOf(KEPT_BLOCK to place.anchor?.block, KEPT_OFFSET to place.anchor?.offset, KEPT_BELOW to place.below,
                    KEPT_WIDTH to place.lineSize.width, KEPT_HEIGHT to place.lineSize.height, KEPT_SHIFT to place.shift)
            },
            restore = { values ->
                val anchor = (values[KEPT_BLOCK] as? Int)?.let { TextAnchor(it, values[KEPT_OFFSET] as? Int ?: 0) }
                val line = IntSize(values[KEPT_WIDTH] as? Int ?: 0, values[KEPT_HEIGHT] as? Int ?: 0)
                val kept = PageOpening.Kept(anchor, values[KEPT_BELOW] as? Int, line, values[KEPT_SHIFT] as? Int ?: 0)

                ChapterList(LazyListState(), blocks, ReaderPageVisit(kept, initialized = true))
            },
        )
    }
}

private fun ChapterList.kept(): PageOpening.Kept {
    val anchor = topAnchor()
    val (index, offset) = target(anchor)
    val top = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }?.offset

    return PageOpening.Kept(anchor, belowText(), lineSize, top?.let { -it - offset } ?: 0)
}

/** How far down the end of the chapter the screen starts, in pixels; null while a part of the text shows. */
private fun ChapterList.belowText(): Int? =
    state.layoutInfo.visibleItemsInfo.firstOrNull()?.takeIf { it.index >= endItem }?.let { -it.offset }

/** Shows the page where it was left, from the next layout, the first one included. */
internal fun ChapterList.requestScrollTo(kept: PageOpening.Kept) {
    val (index, offset) = target(kept)

    state.requestScrollToItem(index, offset)
}

private fun ChapterList.target(kept: PageOpening.Kept): Pair<Int, Int> {
    if (kept.below != null) return endItem to kept.below

    val (index, offset) = target(kept.anchor)

    return index to (offset + if (kept.lineSize == lineSize) kept.shift else 0)
}

/** The item and its scroll offset that bring [position] to the top of the list, the heading for the start. */
internal fun ChapterList.target(position: ChapterPosition): Pair<Int, Int> {
    if (blocks.isEmpty() || position == ChapterPosition.START) return 0 to 0

    val block = position.block.toInt().coerceIn(blocks.indices)
    val height = textLayout(block)?.size?.height ?: 0
    // Rounded up, so that the position reads back unchanged however the height of the paragraph divides.
    val below = (height * position.blockOffset.coerceIn(0, LAST_OFFSET) + OFFSET_SCALE - 1) / OFFSET_SCALE

    return item(block) to gapAbove(block) + below.toInt()
}

/** Shows [position] at the top from the next layout, the first one included, so that the page reads it back. */
internal fun ChapterList.requestScrollTo(position: ChapterPosition) {
    val (index, offset) = target(position)

    state.requestScrollToItem(index, offset)
}

/** Whether the discussion under the chapter shows, [discussionTop] being its top in the end of the page. */
fun ChapterList.discussionShown(discussionTop: Int): Boolean {
    val layout = state.layoutInfo
    val end = layout.visibleItemsInfo.firstOrNull { it.index == endItem }

    return discussionTop > 0 && end != null && end.offset + discussionTop <= layout.viewportEndOffset
}

/**
 * The paragraph whose text lies under [local], a point of the list, and the point in its text. Only the item under the
 * point has its text laid out, so that a touch measures one paragraph at most.
 */
internal fun ChapterList.paragraphAt(local: Offset): Pair<Int, Offset>? {
    val inset = type?.inset ?: 0
    val info = state.layoutInfo.visibleItemsInfo.firstOrNull { local.y >= it.offset && local.y < it.offset + it.size }
    val block = info?.let { it.index - HEADING_ITEMS }?.takeIf { it in blocks.indices }
    val layout = block?.let(::textLayout)

    return if (info == null || block == null || layout == null) null else {
        val point = local - Offset(inset.toFloat(), (info.offset + gapAbove(block)).toFloat())
        val size = layout.size

        (block to point).takeIf { point.x in 0f..size.width.toFloat() && point.y in 0f..size.height.toFloat() }
    }
}
