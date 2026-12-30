package com.novelrealm.mobile.core.data.image

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.allowRgb565
import coil3.request.bitmapConfig
import coil3.size.Precision
import coil3.size.Scale
import coil3.toBitmap
import java.io.File

/** Coil reads the orientation and samples during decode. A picker URI may name different bytes on its next use. */
internal suspend fun Context.softwareImage(source: Any, edge: Int, precision: Precision): Bitmap? {
    val request = ImageRequest.Builder(this)
        .data(source)
        .size(edge, edge)
        .scale(Scale.FIT)
        .precision(precision)
        .allowHardware(false)
        .allowRgb565(false)
        .bitmapConfig(Bitmap.Config.ARGB_8888)

    if (source is Uri || source is File) {
        request.memoryCachePolicy(CachePolicy.DISABLED).diskCachePolicy(CachePolicy.DISABLED)
    }

    val result = imageLoader.execute(request.build()) as? SuccessResult

    return result?.image?.takeIf { it.width > 0 && it.height > 0 }?.toBitmap()
}
