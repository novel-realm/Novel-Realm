package com.novelrealm.mobile.core.data.composer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.bitmapConfig
import coil3.size.Precision
import coil3.size.Scale
import coil3.toBitmap
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * Turns a picture of the gallery into the JPEG the draft keeps: upright, at most [MAX_EDGE] pixels on its long edge,
 * on white where it was transparent. The image loader of the app decodes it, turned as its EXIF orientation says. The
 * server encodes it again; this only keeps the upload small.
 */
class DraftImageEncoder(private val context: Context, private val folder: File,
    private val worker: CoroutineDispatcher) {
    suspend fun encode(uri: Uri): DraftImage? {
        val request = ImageRequest.Builder(context).data(uri).size(MAX_EDGE, MAX_EDGE).scale(Scale.FIT)
            .precision(Precision.INEXACT).allowHardware(false).bitmapConfig(Bitmap.Config.ARGB_8888)
            .memoryCachePolicy(CachePolicy.DISABLED).build()
        val decoded = (context.imageLoader.execute(request) as? SuccessResult)?.image?.toBitmap() ?: return null

        return withContext(worker) {
            try {
                write(fitted(decoded))
            } catch (_: IOException) {
                null
            } catch (_: OutOfMemoryError) {
                null
            }
        }
    }

    /**
     * Deletes the pictures that no file of [posts], read in this order, names: a composer closed while it was still
     * preparing them left them here. One written since [before] can belong to a composer open now, which has not kept
     * it in its draft yet.
     */
    suspend fun sweep(before: Long, posts: List<File>) = withContext(worker) {
        val stray = folder.listFiles().orEmpty().filter { it.lastModified() < before }

        if (stray.isEmpty()) return@withContext

        val texts = posts.asSequence().flatMap { root -> root.walk().onEnter { it != folder } }
            .filter { it.isFile }.mapNotNull(::read).toList()

        stray.filter { picture -> texts.none { picture.name in it } }.forEach(File::delete)
    }

    private fun fitted(bitmap: Bitmap): Bitmap {
        val scale = MAX_EDGE.toFloat() / max(bitmap.width, bitmap.height)

        if (scale >= 1f) return bitmap

        return bitmap.scale((bitmap.width * scale).roundToInt().coerceAtLeast(1),
            (bitmap.height * scale).roundToInt().coerceAtLeast(1))
    }

    private fun write(bitmap: Bitmap): DraftImage {
        val opaque = createBitmap(bitmap.width, bitmap.height)
        Canvas(opaque).apply {
            drawColor(Color.WHITE)
            drawBitmap(bitmap, 0f, 0f, null)
        }

        folder.mkdirs()

        val file = File(folder, "${UUID.randomUUID()}.jpg")
        file.outputStream().use { opaque.compress(Bitmap.CompressFormat.JPEG, QUALITY, it) }

        return DraftImage(file.path, opaque.width, opaque.height)
    }

    private companion object {
        const val MAX_EDGE = 2048
        const val QUALITY = 85
    }
}
