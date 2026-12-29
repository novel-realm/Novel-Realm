package com.novelrealm.mobile.feature.reader.quote.handles

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteBoundary
import com.novelrealm.mobile.feature.reader.quote.selection.QuotePosition
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteRange
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteSelectionState

internal data class SelectionHandle(val boundary: QuoteBoundary, val caret: Rect) {
    fun center(radius: Float, width: Float): Offset {
        val x = caret.center.x + if (boundary == QuoteBoundary.START) -radius else radius

        return Offset(x.coerceIn(radius, maxOf(radius, width - radius)), caret.bottom + radius)
    }

    fun target(radius: Float, touchRadius: Float, area: Rect): Rect? {
        val knob = center(radius, area.width)

        if (knob.y < 0f || knob.y > area.height) return null

        val side = 2f * touchRadius
        val left = (knob.x - touchRadius).coerceIn(0f, (area.width - side).coerceAtLeast(0f))
        val top = (knob.y - touchRadius).coerceIn(0f, (area.height - side).coerceAtLeast(0f))

        return Rect(left, top, left + side, top + side)
    }
}

internal data class HandleDrag(val boundary: QuoteBoundary, val origin: QuotePosition, val finger: Offset,
    val grip: Offset)

/**
 * Track the finger in viewport coordinates because the chapter can scroll beneath a held handle. [scroll] is the list
 * of the chapter, which the handles scroll.
 */
@Stable
internal class SelectionViewportState(val quote: QuoteSelectionState, val scroll: ScrollableState) {
    var bounds by mutableStateOf(Rect.Zero)
    var drag by mutableStateOf<HandleDrag?>(null)
        private set
    private var tickedAt: QuotePosition? = null
    /** How far the chapter has scrolled, which turns a place in the chapter into one on screen. */
    val shift: Float get() = quote.layout.shift
    private val documentOrigin: Offset get() = bounds.topLeft + Offset(0f, shift)

    fun handle(boundary: QuoteBoundary): SelectionHandle? {
        val point = quote.drawn?.at(boundary) ?: return null

        return quote.layout.caret(point, boundary)?.let { SelectionHandle(boundary, it.translate(-documentOrigin)) }
    }

    fun begin(finger: Offset, radius: Float, touchRadius: Float): Boolean {
        val range = quote.range

        if (range == null) return false

        val handles = QuoteBoundary.entries.mapNotNull(::handle).filter { it.target(radius,
            touchRadius, bounds)?.contains(finger) == true }
        val nearest = handles.minByOrNull { (it.center(radius, bounds.width) - finger).getDistance() }
        drag = nearest?.let { HandleDrag(it.boundary, range.at(it.boundary), finger, it.caret.center - finger) }
        tickedAt = drag?.let { quote.range?.at(it.boundary) }

        return drag != null
    }

    fun move(finger: Offset): Boolean {
        drag = drag?.copy(finger = finger)

        return updateEndpoint()
    }

    fun updateEndpoint(): Boolean {
        val held = drag ?: return false
        val point = quote.move(held.boundary, documentOrigin + held.finger + held.grip, held.origin)?.at(held.boundary)
        val crossed = point != null && tickedAt?.let { crossesWord(quote.blocks, it, point) } == true

        if (point != null && (crossed || tickedAt == null)) tickedAt = point

        return crossed
    }

    fun paragraphUnder(finger: Offset): Pair<Int, Offset>? = quote.layout.paragraphUnder(documentOrigin + finger)

    fun selectWordAt(finger: Offset): Boolean {
        val under = paragraphUnder(finger) ?: return false

        return quote.selectWord(under.first, under.second)
    }

    fun release() {
        drag = null
        tickedAt = null
    }

    fun scrollDistance(y: Float, edge: Float, maxStep: Float): Float {
        val fraction = when {
            y < edge -> (y - edge) / edge
            y > bounds.height - edge -> (y - bounds.height + edge) / edge
            else -> 0f
        }

        val step = fraction.coerceIn(-1f, 1f) * maxStep
        val paragraphs = quote.layout.paragraphs
        // The first and the last paragraphs have bounds only once the page lays them out: until then the text goes on.
        val edgeParagraph = (if (step < 0f) paragraphs.firstOrNull() else paragraphs.lastOrNull())?.takeIf { it.shown }

        return when {
            paragraphs.isEmpty() -> 0f
            edgeParagraph == null -> step
            step < 0f -> maxOf(step, -(documentOrigin.y + edge - edgeParagraph.bounds.top).coerceAtLeast(0f))
            else -> minOf(step, (edgeParagraph.bounds.bottom - documentOrigin.y - bounds.height + edge)
                .coerceAtLeast(0f))
        }
    }
}

private fun QuoteRange.at(boundary: QuoteBoundary): QuotePosition =
    if (boundary == QuoteBoundary.START) start else end

@Composable
internal fun rememberSelectionViewportState(quote: QuoteSelectionState, scroll: ScrollableState):
    SelectionViewportState =
    remember(quote, scroll) { SelectionViewportState(quote, scroll) }
