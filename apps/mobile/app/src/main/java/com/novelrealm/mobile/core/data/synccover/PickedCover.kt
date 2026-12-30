package com.novelrealm.mobile.core.data.synccover

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.novelrealm.mobile.core.data.card.prints.media.CardMediaRepository
import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException
import java.io.InputStream
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.withContext

/** The JPEG of a very detailed image can pass 2 MB: its quality then goes down by steps until the server takes it. */
private const val JPEG_QUALITY = 90
private const val LEAST_JPEG_QUALITY = 50
private const val JPEG_QUALITY_STEP = 20

/**
 * The image a member picked for a cover, as the server keeps it: its own bytes when they are a JPEG, PNG or WebP of at
 * most 2 MB and 50 million pixels, which hash to the same name on every device; any other image, a HEIC photo or a
 * larger one, as a JPEG of it at most 1920 pixels on a side and 2 MB, so that the sync carries it too.
 */
class PickedCover(
    private val context: Context,
    private val media: CardMediaRepository,
    private val io: CoroutineContext,
) {

    /** The bytes of the cover at [image], or null when it cannot be read as an image. */
    suspend fun bytes(image: Uri): ByteArray? = withContext(io) {
        val raw = read(image)

        when {
            raw == null -> null
            CustomCovers.isSyncable(raw) && isDecodable(raw) -> raw
            else -> jpeg(image)
        }
    }

    /** Whether the platform reads an image in [bytes], by its header alone, that the server would decode too. */
    private fun isDecodable(bytes: ByteArray): Boolean {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }

        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)

        return bounds.outWidth > 0 && bounds.outWidth.toLong() * bounds.outHeight <= MAX_COVER_PIXELS
    }

    private suspend fun jpeg(image: Uri): ByteArray? {
        val bitmap = media.image(image, enlarge = false) ?: return null

        return (JPEG_QUALITY downTo LEAST_JPEG_QUALITY step JPEG_QUALITY_STEP).firstNotNullOfOrNull { quality ->
            ByteArrayOutputStream()
                .takeIf { bitmap.compress(Bitmap.CompressFormat.JPEG, quality, it) && it.size() <= MAX_COVER_BYTES }
                ?.toByteArray()
        }
    }

    private fun read(image: Uri): ByteArray? = try {
        context.contentResolver.openInputStream(image)?.use { it.readAtMost(MAX_COVER_BYTES + 1) }
    } catch (_: FileNotFoundException) {
        null
    }
}

/** The first [limit] bytes of the stream at most, so that a photo of 40 MB is never read whole. */
private fun InputStream.readAtMost(limit: Int): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)

    while (out.size() < limit) {
        val read = read(buffer, 0, minOf(buffer.size, limit - out.size()))

        if (read < 0) break

        out.write(buffer, 0, read)
    }

    return out.toByteArray()
}
