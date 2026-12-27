package com.novelrealm.mobile.core.ui.activity

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import coil3.compose.AsyncImage
import com.novelrealm.client.model.GifResponse
import com.novelrealm.client.model.PostContentResponse
import com.novelrealm.client.model.PostMediaResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.color.NrPigment
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.network.resolveImageUrl
import com.novelrealm.mobile.core.ui.gif.AnimatedGif
import com.novelrealm.mobile.core.ui.gif.GifBadge
import com.novelrealm.mobile.core.ui.gif.GifSource
import com.novelrealm.mobile.core.ui.gif.gifAspectRatio
import com.novelrealm.mobile.core.ui.gif.shownGifRatio

// Older clients need the still in media to display a GIF.
internal val PostContentResponse.photos: List<PostMediaResponse>
    get() = if (gif == null) media else emptyList()

/**
 * The images of a post: one at its own ratio, between 4:5 and 1.91:1, or two to four in a 4:3 grid, as X lays them
 * out. A tap opens the viewer at the one tapped; a long press reaches the post's menu, which the row owns.
 */
@Composable
internal fun PostImages(media: List<PostMediaResponse>, events: PostMediaActions, format: PostFormat,
    modifier: Modifier = Modifier) {
    val ratio = remember(media) { imagesRatio(media.map { it.width to it.height }) }
    val frame = if (format == PostFormat.Activity) modifier.framed() else modifier

    PhotoGrid(ratio, media.size, frame) { index, place ->
        val item = media[index]

        AsyncImage(resolveImageUrl(item.url), item.alt, place.fillMaxSize().background(mediaColour(item.colour))
            .mediaTap(stringResource(R.string.ui_post_expand_image_description), events, index),
                contentScale = ContentScale.Crop)
    }
}

@Composable
internal fun PostGif(gif: GifResponse, modifier: Modifier = Modifier) {
    val appearance = materialAppearance()
    val ratio = shownGifRatio(gifAspectRatio(gif.width, gif.height))

    Box(modifier.fillMaxWidth().aspectRatio(ratio).clip(NrShape.medium).background(appearance.colors.surfaceSubtle)) {
        AnimatedGif(GifSource(gif.url, gif.previewUrl.ifBlank { gif.url }, appearance.motion),
            contentScale = ContentScale.Fit, stillDescription = stringResource(R.string.ui_composer_gif_description))
        GifBadge(Modifier.align(Alignment.BottomStart).padding(NrSpace.sm))
    }
}

/** A tap on a post's media opens it in the viewer; a long press opens the post's menu, as anywhere on the post. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
@ReadOnlyComposable
internal fun Modifier.mediaTap(label: String, events: PostMediaActions, index: Int): Modifier {
    val open = events.media ?: return this

    return combinedClickable(onClickLabel = label,
        onLongClickLabel = events.menu?.let { stringResource(R.string.ui_post_actions_description) },
        onLongClick = events.menu, onClick = { open(index) })
}

@Composable
fun MediaGrid(ratio: Float, count: Int, modifier: Modifier = Modifier,
    tile: @Composable (Int, Modifier) -> Unit) = PhotoGrid(ratio, count, modifier.framed(), tile)

@Composable
private fun Modifier.framed() = border(NrLayout.hairline, materialAppearance().colors.outline, NrShape.medium)

@Composable
private fun PhotoGrid(ratio: Float, count: Int, modifier: Modifier = Modifier,
    tile: @Composable (Int, Modifier) -> Unit) {
    val gap = Arrangement.spacedBy(NrSpace.hair)

    Row(modifier.fillMaxWidth().aspectRatio(ratio).clip(NrShape.medium), gap) {
        gridColumns(count).forEach { column ->
            Column(Modifier.weight(1f).fillMaxHeight(), gap) {
                column.forEach { index -> tile(index, Modifier.weight(1f).fillMaxWidth()) }
            }
        }
    }
}

/**
 * The indexes of the tiles in each column of the grid: one image alone, two side by side, the first beside the two
 * others stacked, or four in two rows of two, which are two columns of two.
 */
private fun gridColumns(count: Int): List<List<Int>> = when (count) {
    1 -> listOf(listOf(0))
    2 -> listOf(listOf(0), listOf(1))
    TRIO -> listOf(listOf(0), listOf(1, 2))
    else -> List(2) { column -> listOf(column, column + 2) }
}

/** The ratio of a set of images given as width and height: the image's own, clamped, or the grid's. */
fun imagesRatio(sizes: List<Pair<Int, Int>>): Float {
    val single = sizes.singleOrNull() ?: return GRID_RATIO
    val (width, height) = single

    return if (width <= 0 || height <= 0) GRID_RATIO else (width.toFloat() / height).coerceIn(MIN_RATIO, MAX_RATIO)
}

/** The colour the server read in an image, as RGB, to fill its place while it loads. */
internal fun mediaColour(rgb: Int): Color = NrPigment.argb(OPAQUE or rgb)

private const val OPAQUE = 0xFF shl 24
private const val MIN_RATIO = 0.8f
private const val MAX_RATIO = 1.91f
private const val GRID_RATIO = 4f / 3f
private const val TRIO = 3
