package com.novelrealm.mobile.core.ui.gif

import android.os.Build
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.gif.AnimatedImageDecoder
import coil3.gif.GifDecoder
import coil3.request.ImageRequest
import com.novelrealm.client.model.GifResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.color.NrPigment
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.motion.platformMotion
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrEmojiGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.designsystem.theme.gifBadge
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.ui.image.BrokenImage

private const val DEFAULT_GIF_RATIO = 4f / 3f
private const val FRAME_BACKGROUND_ALPHA = 0.06f
private const val BADGE_BACKGROUND_ALPHA = 0.55f
private val COMMENT_GIF_MAX_WIDTH = NrSize.expandedBar * 2
private val COMMENT_GIF_MAX_HEIGHT = NrSize.expandedBar * 2

internal fun gifAspectRatio(width: Int, height: Int): Float =
    if (width > 0 && height > 0) width.toFloat() / height else DEFAULT_GIF_RATIO

internal data class GifSource(val gifUrl: String, val stillUrl: String, val motion: NrMotion? = null)

/** Which layers of a GIF are composed: the still, the animation, or both while the animation loads over its still. */
internal data class GifLayers(val still: Boolean, val animation: Boolean)

/**
 * The layers of a GIF. Only a GIF on screen animates: each frame of an animation redraws its window, so a GIF scrolled
 * out of the reader's page would keep it drawing. Until its first layout says where it lies, a GIF that may animate
 * loads nothing rather than start the wrong request. The still stays under the animation until the animation shows,
 * unless both are the same file, which the animation then loads alone.
 */
internal fun gifLayers(animate: Boolean, inView: Boolean?, separateStill: Boolean, animationShown: Boolean): GifLayers =
    when {
        !animate -> GifLayers(still = true, animation = false)
        inView == null -> GifLayers(still = false, animation = false)
        !inView -> GifLayers(still = true, animation = false)
        else -> GifLayers(still = separateStill && !animationShown, animation = true)
    }

/** Whether nothing of a GIF can show: each layer it is drawn with is among those that [failed]. */
internal fun GifLayers.broken(source: GifSource, failed: Set<String>): Boolean = (still || animation) &&
    (!still || source.stillUrl in failed) && (!animation || source.gifUrl in failed)

@Composable
internal fun BoxScope.AnimatedGif(
    source: GifSource,
    contentScale: ContentScale = ContentScale.Crop,
    stillDescription: String? = null,
    onLoad: ((width: Float, height: Float) -> Unit)? = null,
) {
    val animate = (source.motion ?: platformMotion()) == NrMotion.Full
    var inView by remember { mutableStateOf<Boolean?>(null) }
    var animationShown by remember(source.gifUrl) { mutableStateOf(false) }
    var broken by remember(source) { mutableStateOf(emptySet<String>()) }
    val reportSize: (AsyncImagePainter.State.Success) -> Unit = { success ->
        val size = success.painter.intrinsicSize

        if (onLoad != null && size.isSpecified) onLoad(size.width, size.height)
    }

    val layers = gifLayers(animate, inView, separateStill = source.stillUrl != source.gifUrl, animationShown)

    // boundsInWindow is clipped by the scrolling ancestors: it is empty once the GIF has left the screen.
    val tracking = if (animate) Modifier.onGloballyPositioned { inView = !it.boundsInWindow().isEmpty } else Modifier

    Box(Modifier.matchParentSize().then(tracking)) {
        if (layers.still) {
            AsyncImage(model = rememberStillRequest(source.stillUrl), contentDescription = stillDescription,
                modifier = Modifier.matchParentSize(), contentScale = contentScale,
                onError = { broken += source.stillUrl },
                onSuccess = { success ->
                    broken -= source.stillUrl
                    reportSize(success)
                })
        }

        if (layers.animation) {
            AsyncImage(model = rememberAnimationRequest(source),
                contentDescription = stillDescription.takeUnless { layers.still },
                modifier = Modifier.matchParentSize(), contentScale = contentScale,
                onError = { broken += source.gifUrl },
                onSuccess = { success ->
                    animationShown = true
                    broken -= source.gifUrl
                    reportSize(success)
                })
        }

        if (layers.broken(source, broken)) {
            BrokenImage(Modifier.align(Alignment.Center), NrPigment.artworkPlaceholder)
        }
    }
}

@Composable
private fun rememberStillRequest(url: String): ImageRequest {
    val context = LocalContext.current.applicationContext

    return remember(context, url) { ImageRequest.Builder(context).data(url).memoryCacheKey(stillKey(url)).build() }
}

/** The animation, drawn over the still it replaces when that still is in memory, as after a return to the screen. */
@Composable
private fun rememberAnimationRequest(source: GifSource): ImageRequest {
    val context = LocalContext.current.applicationContext

    return remember(context, source.gifUrl, source.stillUrl) {
        val decoder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) AnimatedImageDecoder.Factory()
            else GifDecoder.Factory()

        ImageRequest.Builder(context).data(source.gifUrl).decoderFactory(decoder)
            .placeholderMemoryCacheKey(stillKey(source.stillUrl)).build()
    }
}

private fun stillKey(url: String): String = "gif-still:$url"

@Composable
fun CommentGif(
    gif: GifResponse,
    modifier: Modifier = Modifier,
    owner: NrAppearance = materialAppearance(),
    heart: GifHeart? = null,
) {
    val gifUrl = gif.url
    // The size the picker gave spares the jump of a GIF measured once it loads.
    val known = gifAspectRatio(gif.width, gif.height).takeIf { gif.width > 0 && gif.height > 0 }
    var ratio by remember(gifUrl) { mutableStateOf(GifRatioCache.ratioOf(gifUrl) ?: known) }

    Box(
        modifier = modifier
            .then(if (owner.motion == NrMotion.Full) Modifier.animateContentSize() else Modifier)
            .widthIn(max = COMMENT_GIF_MAX_WIDTH)
            .heightIn(max = COMMENT_GIF_MAX_HEIGHT)
            .aspectRatio(shownGifRatio(ratio ?: DEFAULT_GIF_RATIO))
            .clip(NrShape.medium)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = FRAME_BACKGROUND_ALPHA)),
    ) {
        AnimatedGif(
            source = GifSource(gifUrl = gifUrl, stillUrl = gif.previewUrl.ifBlank { gifUrl }, motion = owner.motion),
            contentScale = ContentScale.Fit,
            stillDescription = stringResource(R.string.ui_gif_label),
            onLoad = { width, height ->
                if (ratio == null) ratio = GifRatioCache.record(gifUrl, width, height)
            },
        )

        GifBadge(modifier = Modifier.align(Alignment.BottomStart).padding(NrSocialGeometry.lineGap))

        heart?.let { GifHeartButton(it, owner.dark, Modifier.align(Alignment.TopEnd)) }
    }
}

@Composable
internal fun GifBadge(modifier: Modifier = Modifier) {
    NrText(NrTextRole.Inherit, stringResource(R.string.ui_gif_label), modifier
            .clip(NrShape.tiny)
            .background(NrPigment.black.copy(alpha = BADGE_BACKGROUND_ALPHA))
            .padding(horizontal = NrEmojiGeometry.mark, vertical = NrSpace.hair),
        NrTextOptions(style = MaterialTheme.typography.gifBadge,
            fontWeight = FontWeight.Bold, color = NrPigment.white))
}
