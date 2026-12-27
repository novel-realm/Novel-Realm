// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/presentation/manga/components/MangaCover.kt and
// app/src/main/res/drawable/cover_error.xml (the placeholder and the error cover).
// Modified for Novel Realm: the frame of the Nr* kit, the headers of a source, and the copy in memory of another size;
// a cover is an address, or the data an image fetcher of the app takes, such as a novel of the phone's database.
package com.novelrealm.mobile.core.ui.novel

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.paint
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.Options
import com.novelrealm.mobile.core.designsystem.color.NrPigment
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Accents
import com.novelrealm.mobile.core.network.resolveImageUrl

const val COVER_RATIO_BOOK = NrLayout.coverRatio
const val COVER_RATIO_SQUARE = 1f

/** How a cover is framed. */
@Immutable
data class CoverFrame(val ratio: Float = COVER_RATIO_BOOK, val shape: Shape = NrShape.medium,
    val fallbackTitle: String? = null, val artworkKey: String? = null)

private val bindings = listOf(Accents.emerald, Accents.azure, Accents.crimson, Accents.amber, Accents.violet)

internal fun coverTone(key: String) = bindings[Math.floorMod(key.hashCode(), bindings.size)].inkLight

internal fun coverData(cover: Any?): Any? = when {
    cover !is String? -> cover
    cover?.startsWith("android.resource://") == true -> cover
    else -> resolveImageUrl(cover)
}

/**
 * The cover [cover]: the address of an image, or what an image fetcher of the app takes, such as a novel of the
 * phone's database, whose cover is fetched as Mihon's are.
 */
@Composable
fun NovelCover(cover: Any?, contentDescription: String?, modifier: Modifier = Modifier,
    frame: CoverFrame = CoverFrame()) {
    NovelArtwork(cover, contentDescription, modifier.aspectRatio(frame.ratio), frame)
}

/**
 * As Mihon's MangaCover, a cover is the image alone, its placeholder and its error cover painters of the image rather
 * than nodes under it; with no address, it is the error cover alone.
 */
@Composable
internal fun NovelArtwork(cover: Any?, contentDescription: String?, modifier: Modifier = Modifier,
    frame: CoverFrame = CoverFrame()) {
    val url = coverData(cover)
    val brokenImage = rememberVectorPainter(Icons.Filled.BrokenImage)
    val missing = remember(brokenImage) { MissingCoverPainter(brokenImage) }

    val clipped = modifier.clip(frame.shape).clearAndSetSemantics {
        contentDescription?.let { this.contentDescription = it }
    }

    if (url == null) {
        Spacer(clipped.paint(missing))
    } else {
        CoverImage(rememberCoverRequest(url), missing, clipped)
    }
}

/**
 * The cover at the size of its place, which draws at once the copy in memory of the same image at another size, such
 * as the thumbnail of a list under the larger cover of a novel's page, until its own size arrives. The calls of the
 * images give the cover of a site the headers of its source, such as the Referer a site asks of its images.
 */
@Composable
fun rememberCoverRequest(url: Any): ImageRequest {
    val context = LocalContext.current.applicationContext

    return remember(context, url) {
        val request = ImageRequest.Builder(context).data(url)
        // The key of the copy in memory: the address itself, or what the app's keyer gives the data, as for a novel.
        val key = if (url is String) url else context.imageLoader.components.key(url, Options(context))

        if (key != null) request.placeholderMemoryCacheKey(key)

        request.build()
    }
}

@Composable
private fun CoverImage(request: ImageRequest, missing: Painter, modifier: Modifier = Modifier) {
    val states = remember(missing) { { state: AsyncImagePainter.State -> coverState(state, missing) } }

    AsyncImage(request, null, modifier, transform = states, contentScale = ContentScale.Crop)
}

/**
 * Mihon's placeholder while the image loads without a copy in memory, which keeps the copy of another size when there
 * is one, and Mihon's error cover once it failed.
 */
private fun coverState(state: AsyncImagePainter.State, missing: Painter): AsyncImagePainter.State = when (state) {
    is AsyncImagePainter.State.Loading -> if (state.painter == null) state.copy(painter = loadingCover) else state
    is AsyncImagePainter.State.Error -> state.copy(painter = missing)
    else -> state
}

/** Mihon's CoverPlaceholderColor, a grey that reads on a light page and a dark one alike. */
private val coverPlaceholder = NrPigment.artworkPlaceholder
private val loadingCover = ColorPainter(coverPlaceholder)
private val placeholderTint = ColorFilter.tint(coverPlaceholder)

/** Mihon's cover_error sets its icon of 24 dp in a square of 120 dp cropped to the cover: a fifth of its long side. */
private const val BROKEN_IMAGE_SHARE = 0.2f

/** Mihon's cover_error: the placeholder's grey, and a broken image of the same grey in its centre. */
private class MissingCoverPainter(private val mark: Painter) : Painter() {
    override val intrinsicSize: Size = Size.Unspecified

    override fun DrawScope.onDraw() {
        val side = size.maxDimension * BROKEN_IMAGE_SHARE

        drawRect(coverPlaceholder)
        translate((size.width - side) / 2, (size.height - side) / 2) {
            with(mark) { draw(Size(side, side), colorFilter = placeholderTint) }
        }
    }
}
