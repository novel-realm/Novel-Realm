package com.novelrealm.mobile.core.ui.card.alone

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.scale
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.request.transformations
import coil3.size.Precision
import coil3.size.Scale
import coil3.size.Size
import coil3.transform.Transformation
import com.novelrealm.mobile.core.designsystem.color.NrPigment
import com.novelrealm.mobile.core.designsystem.theme.materialColors
import com.novelrealm.mobile.core.ui.image.blurredCopy

private const val BLURRED_PIXELS = 40
private const val MAX_BLURRED_HEIGHT = BLURRED_PIXELS * 2
private const val BLUR_PASSES = 6
private const val ZOOM = 1.21f

/**
 * The room around a card alone on the screen: [picture], a Bitmap or anything the image loader reads, so blurred that
 * only its colours remain, under a veil. [spare] takes its place when it cannot be read.
 */
@Composable
fun CardGround(picture: Any?, modifier: Modifier = Modifier, spare: Any? = null) {
    val context = LocalContext.current.applicationContext
    var missing by remember(picture) { mutableStateOf(picture == null) }
    val shown = if (missing) spare else picture
    val request = remember(context, shown) { shown?.let { groundRequest(context, it) } }

    Box(modifier.background(NrPigment.black).clipToBounds()) {
        if (request != null) AsyncImage(request, null, Modifier.fillMaxSize().scale(ZOOM),
            onError = { missing = true }, contentScale = ContentScale.Crop)

        Box(Modifier.fillMaxSize().background(materialColors().overlay))
    }
}

private fun groundRequest(context: Context, picture: Any): ImageRequest = ImageRequest.Builder(context).data(picture)
    .size(BLURRED_PIXELS).scale(Scale.FIT).precision(Precision.EXACT).allowHardware(false)
    .transformations(GroundBlur).crossfade(false).build()

private object GroundBlur : Transformation() {
    override val cacheKey = "novelrealm.card.ground"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap =
        (1..BLUR_PASSES).fold(input.sampleForBlur()) { blurred, _ -> blurred.blurredCopy() }

    // The editor supplies an already decoded bitmap, so the decoder's request size does not limit it.
    private fun Bitmap.sampleForBlur(): Bitmap {
        if (width <= BLURRED_PIXELS && height <= MAX_BLURRED_HEIGHT) return this

        val columns = minOf(BLURRED_PIXELS, MAX_BLURRED_HEIGHT * width / height).coerceAtLeast(1)
        val rows = minOf(MAX_BLURRED_HEIGHT, BLURRED_PIXELS * height / width).coerceAtLeast(1)

        return scale(columns, rows)
    }
}
