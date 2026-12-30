package com.novelrealm.mobile.core.ui.bookcard

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.request.transformations
import coil3.size.Precision
import coil3.size.Scale
import coil3.size.Size
import coil3.transform.Transformation
import com.novelrealm.mobile.core.ui.image.blurredCopy
import com.novelrealm.mobile.core.ui.image.softenedIfLight
import com.novelrealm.mobile.core.designsystem.theme.materialDark
import com.novelrealm.mobile.core.ui.novel.coverData

private const val THUMBNAIL_PIXELS = 128

private const val NOVEL_OPACITY = 0.20f
private const val POST_OPACITY = 0.30f
private const val COMPOSER_OPACITY = 0.36f
private const val MESSAGE_OPACITY = 0.42f
private const val COMPOSER_FADE = 0.72f
private const val MESSAGE_FADE = 1.15f
private const val POST_ZOOM = 1.07f
private const val COMPOSER_ZOOM = 1.16f
private const val MESSAGE_ZOOM = 1.10f

enum class BookSurface(internal val opacity: Float, internal val fade: Float, internal val zoom: Float,
    internal val plain: Dp = 0.dp) {
    Novel(NOVEL_OPACITY, 1f, 1f),
    Post(POST_OPACITY, 1f, POST_ZOOM, 46.dp),
    Quote(Post.opacity, Post.fade, Post.zoom, Post.plain),
    Composer(COMPOSER_OPACITY, COMPOSER_FADE, COMPOSER_ZOOM),
    Message(MESSAGE_OPACITY, MESSAGE_FADE, MESSAGE_ZOOM),
}

/** [Post][BookSurface.Post] includes the action row. Its last 46 dp are plain. */
@Composable
fun BookBackdrop(cover: Any?, surface: BookSurface, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val base = when (surface) {
        BookSurface.Composer -> colors.surfaceContainerHighest
        BookSurface.Quote -> colors.surfaceContainerHigh
        else -> colors.background
    }

    val model = coverData(cover)
    val dark = materialDark()
    val opacity = if (dark) surface.opacity else BookSurface.Novel.opacity

    Box(modifier.background(base)) {
        if (model != null) {
            val context = LocalContext.current.applicationContext
            val request = remember(context, model, dark) { backdropRequest(context, model, dark) }

            AsyncImage(request, null, Modifier.matchParentSize().fade(surface, base),
                contentScale = ContentScale.Crop, alpha = opacity)
        }

        content()
    }
}

// Retain the composed cover during a scroll, without allocating a large texture for tall posts.
internal fun Modifier.cacheBookRow(): Modifier = graphicsLayer {
    compositingStrategy = if (size.height <= size.width) CompositingStrategy.Offscreen else CompositingStrategy.Auto
}

private fun Modifier.fade(surface: BookSurface, color: Color) = clipToBounds().drawWithCache {
    val end = (size.height * surface.fade - surface.plain.toPx()).coerceAtLeast(1f)
    val fade = Brush.verticalGradient(listOf(color.copy(alpha = 0f), color), endY = end)

    onDrawWithContent {
        scale(surface.zoom) { this@onDrawWithContent.drawContent() }
        drawRect(fade)
    }
}

// Coil keys a transformation by the image and requested size. All surfaces use the same size, even on rotation.
internal fun backdropRequest(context: Context, model: Any, dark: Boolean, pixels: Int = THUMBNAIL_PIXELS) =
    ImageRequest.Builder(context).data(model).size(pixels).scale(Scale.FIT).precision(Precision.EXACT)
        .allowHardware(false).transformations(if (dark) DarkCoverBlur else CoverBlur)
        .crossfade(false).build()

private object CoverBlur : Transformation() {
    override val cacheKey = "novelrealm.cover.blur"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap = input.blurredCopy()
}

/** A cover almost white would light the dark page up under the small pale words, such as the age of a post. */
private object DarkCoverBlur : Transformation() {
    override val cacheKey = "novelrealm.cover.blur.dark"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap = input.blurredCopy().softenedIfLight()
}
