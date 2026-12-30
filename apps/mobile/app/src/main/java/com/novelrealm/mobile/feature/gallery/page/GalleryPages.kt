package com.novelrealm.mobile.feature.quote.gallery.page

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BrokenImage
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.elevation.NrElevation
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.placeholder.NrSkeletonBlock
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.network.resolveImageUrl
import com.novelrealm.mobile.core.ui.image.RemoteImage
import com.novelrealm.mobile.feature.quote.gallery.viewer.GalleryItem
import com.novelrealm.mobile.feature.quote.gallery.viewer.GalleryUiState

private const val MAX_ZOOM = 4f
private const val DOUBLE_TAP_ZOOM = 2.5f

/** What a page answers to: a tap shows or hides the chrome; [onZoom] says whether the page shown is zoomed in. */
internal data class PageEvents(val onTap: () -> Unit, val onZoom: (Boolean) -> Unit)

/** One item of the viewer: the zoom of a page left behind goes back to rest. */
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

    when (val item = state.items[page]) {
        is GalleryItem.Card -> CardPage(state, page, item, zoomable)
        is GalleryItem.Image -> RemoteImage(resolveImageUrl(item.url), item.alt, zoomable)
    }
}

/**
 * One card, the largest its ratio lets it be, with the edge of La Forge's stage. While it prints, its place holds at
 * its ratio, pulsing only on the page shown.
 */
@Composable
private fun CardPage(state: GalleryUiState, page: Int, card: GalleryItem.Card, modifier: Modifier = Modifier) {
    val print = state.prints[page]
    val image = remember(print) { print?.asImageBitmap() }
    val outline = materialAppearance().colors.outline
    val quoteDescription = stringResource(R.string.quote_gallery_quote_image_description, card.passage.novel)
    val unavailableDescription = stringResource(R.string.quote_gallery_card_unavailable_description)
    val edge = Modifier.shadow(NrElevation.modal, NrShape.medium).clip(NrShape.medium)
        .border(NrLayout.hairline, outline, NrShape.medium)

    Box(modifier, Alignment.Center) {
        when {
            image != null -> Image(image, quoteDescription,
                Modifier.aspectRatio(image.width.toFloat() / image.height).then(edge), contentScale = ContentScale.Fit)
            page in state.prints -> NrIcon(NrIconSpec(Icons.Outlined.BrokenImage, unavailableDescription),
                Modifier.size(NrSize.iconState))
            else -> CardSkeleton(state.aspect(page), page == state.index, edge)
        }
    }
}

/**
 * The place of a card that prints, with the edge of the stage in [modifier]; a page beside the one shown stays still,
 * so that it ticks no frame.
 */
@Composable
private fun CardSkeleton(aspect: Float, shown: Boolean, modifier: Modifier = Modifier) {
    val appearance = materialAppearance()

    NrSkeletonBlock(Modifier.aspectRatio(aspect).then(modifier),
        if (shown) appearance else appearance.copy(motion = NrMotion.Instant))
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
