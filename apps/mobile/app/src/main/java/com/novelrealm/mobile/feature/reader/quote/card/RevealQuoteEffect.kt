package com.novelrealm.mobile.feature.reader.quote.card

import androidx.compose.animation.core.animate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.spacing.NrReadingGeometry
import com.novelrealm.mobile.core.ui.readertext.TextAnchor
import com.novelrealm.mobile.feature.reader.page.ChapterList
import com.novelrealm.mobile.feature.reader.page.ReaderScreenState
import com.novelrealm.mobile.feature.reader.quote.selection.QuotePosition
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteRange
import com.novelrealm.mobile.feature.reader.quote.selection.shows
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first

private const val REVEAL_MILLIS = 260

internal fun revealDistance(first: Float, last: Float, ceiling: Float, floor: Float): Float = when {
    last > floor -> last - floor
    first < ceiling -> maxOf(first - ceiling, last - floor)
    else -> 0f
}

@Composable
internal fun RevealQuoteEffect(screen: ReaderScreenState, height: Int, motion: NrMotion) {
    val range = screen.quoteCard?.quote?.range ?: return
    val density = LocalDensity.current
    val window = LocalWindowInfo.current.containerSize
    val page = screen.page
    val cardHeight by rememberUpdatedState(height)

    LaunchedEffect(page, range, window) {
        if (!range.fits(screen.blocks)) return@LaunchedEffect

        val ceiling = with(density) { NrReadingGeometry.quoteCeiling.toPx() }

        // The card shrinks at each frame while the system bars leave: a move goes to its end before the next height.
        snapshotFlow { cardHeight }.filter { it > 0 }.conflate().collect { shown ->
            val floor = with(density) {
                window.height - maxOf(NrReadingGeometry.quoteClearance.toPx(), shown.toFloat()) -
                    NrReadingGeometry.quoteLineGap.toPx()
            }

            page.reveal(range, ceiling, floor, motion)
        }
    }
}

private suspend fun ChapterList.reveal(range: QuoteRange, ceiling: Float, floor: Float, motion: NrMotion) {
    snapshotFlow { type != null && state.layoutInfo.visibleItemsInfo.isNotEmpty() }.first { it }

    // A new line width can restore the page just past the paragraph while its card is still open.
    showSentence(range, ceiling.roundToInt())

    val first = lineEdge(range.start, bottom = false)
    val last = lineEdge(range.end, bottom = true)
    val distance = revealDistance(first, last, ceiling, floor)

    if (distance == 0f) return

    val block = if (distance > 0) range.end.block else range.start.block
    val offset = distance - itemTop(block)

    if (!motion.decorated) {
        state.scrollToItem(item(block), offset.roundToInt())

        return
    }

    state.scroll {
        var previous = 0f
        animate(0f, 1f, animationSpec = motion.effect(REVEAL_MILLIS)) { fraction, _ ->
            // As paragraphs enter the list, their measured heights include any discussion marks.
            if (previous < 1f) scrollBy((itemTop(block) + offset) * (fraction - previous) / (1f - previous))
            previous = fraction
        }
    }
}

/**
 * Brings the first line of [range] on screen, [topInset] pixels down the page, unless a paragraph of it shows already:
 * the card then moves the page itself, by what it hides.
 */
internal suspend fun ChapterList.showSentence(range: QuoteRange, topInset: Int) {
    if (shows(range)) return

    val (item, offset) = target(TextAnchor(range.start.block, range.start.offset))

    state.scrollToItem(item, offset - topInset)
}

private fun ChapterList.lineEdge(point: QuotePosition, bottom: Boolean): Float {
    val layout = requireNotNull(textLayout(point.block))
    val line = layout.getLineForOffset(if (bottom) point.offset - 1 else point.offset)
    val edge = if (bottom) layout.getLineBottom(line) else layout.getLineTop(line)

    return viewport.top + itemTop(point.block) + gapAbove(point.block) + edge
}

private fun ChapterList.itemTop(block: Int): Float {
    val index = item(block)
    val visible = state.layoutInfo.visibleItemsInfo
    visible.firstOrNull { it.index == index }?.let { return it.offset.toFloat() }

    val below = index > visible.last().index
    val edge = if (below) visible.last() else visible.first()
    val neighbour = edge.index - item(0)
    val between = if (below) neighbour + 1 until block else block until neighbour
    val text = between.sumOf { gapAbove(it) + requireNotNull(textLayout(it)).size.height }

    return (if (below) edge.offset + edge.size + text else edge.offset - text).toFloat()
}
