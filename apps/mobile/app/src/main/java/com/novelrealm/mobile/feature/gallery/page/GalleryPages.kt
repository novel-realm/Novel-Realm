package com.novelrealm.mobile.feature.gallery.page

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.unit.IntSize
import com.novelrealm.mobile.core.network.resolveImageUrl
import com.novelrealm.mobile.core.ui.image.RemoteImage
import com.novelrealm.mobile.feature.gallery.viewer.GalleryUiState

private const val MAX_ZOOM = 4f
private const val DOUBLE_TAP_ZOOM = 2.5f

/** What a page answers to: a tap shows or hides the chrome; [onZoom] says whether the page shown is zoomed in. */
internal data class PageEvents(val onTap: () -> Unit, val onZoom: (Boolean) -> Unit)

/** One image of the viewer: the zoom of a page left behind goes back to rest. */
@Composable
internal fun GalleryPage(state: GalleryUiState, page: Int, events: PageEvents, modifier: Modifier = Modifier) {
    val shown = page == state.index
    val zoom = rememberZoomState()
    val onZoom by rememberUpdatedState(events.onZoom)

    SideEffect(shown) { if (!shown) zoom.reset() }
    LaunchedEffect(zoom, shown) {
        if (shown) snapshotFlow { zoom.zoomed }.collect { onZoom(it) }
    }

    val zoomable = modifier.fillMaxSize().zoomable(zoom, events.onTap)

    val item = state.items[page]

    RemoteImage(resolveImageUrl(item.url), item.alt, zoomable)
}

@Composable
internal fun rememberZoomState(): ZoomState = remember { ZoomState() }

/** How far a page is zoomed in, from 1 to [MAX_ZOOM], and where its centre moved, in pixels. */
@Stable
internal class ZoomState {
    var scale by mutableFloatStateOf(1f)
        private set
    var offset by mutableStateOf(Offset.Zero)
        private set

    val zoomed: Boolean get() = scale > 1f

    /** A double tap zooms in on the point tapped, or back out. */
    fun toggle(at: Offset, size: IntSize) {
        if (zoomed) return reset()

        scale = DOUBLE_TAP_ZOOM
        offset = clamp(Offset(size.width / 2f - at.x, size.height / 2f - at.y) * (DOUBLE_TAP_ZOOM - 1f), size)
    }

    fun transform(zoom: Float, pan: Offset, size: IntSize) {
        scale = (scale * zoom).coerceIn(1f, MAX_ZOOM)
        offset = if (zoomed) clamp(offset + pan, size) else Offset.Zero
    }

    fun reset() {
        scale = 1f
        offset = Offset.Zero
    }

    /** The page never leaves an edge of the screen bare. */
    private fun clamp(target: Offset, size: IntSize): Offset {
        val reachX = size.width * (scale - 1f) / 2f
        val reachY = size.height * (scale - 1f) / 2f

        return Offset(target.x.coerceIn(-reachX, reachX), target.y.coerceIn(-reachY, reachY))
    }
}

/**
 * A tap, a double tap that zooms, and a pinch that zooms from 1 to [MAX_ZOOM]. One finger pans only once zoomed in,
 * so that at rest a swipe sideways still turns the page and a swipe down still closes the viewer.
 */
internal fun Modifier.zoomable(zoom: ZoomState, onTap: () -> Unit): Modifier = this
    .pointerInput(zoom) { detectTapGestures(onTap = { onTap() }, onDoubleTap = { zoom.toggle(it, size) }) }
    .pointerInput(zoom) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)

            do {
                val event = awaitPointerEvent()
                val fingers = event.changes.count { it.pressed }

                if (fingers > 1 || zoom.zoomed) {
                    zoom.transform(event.calculateZoom(), event.calculatePan(), size)
                    event.changes.filter { it.positionChanged() }.forEach { it.consume() }
                }
            } while (event.changes.any { it.pressed })
        }
    }
    .graphicsLayer {
        scaleX = zoom.scale
        scaleY = zoom.scale
        translationX = zoom.offset.x
        translationY = zoom.offset.y
    }
