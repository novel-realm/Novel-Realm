package com.novelrealm.mobile.core.data.card.prints.media

import android.content.ContentResolver
import android.content.ContentValues
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.IOException
import java.io.OutputStream

private const val PNG_QUALITY = 100
private const val JPEG_QUALITY = 92
private const val SHARE_LIMIT = 4_000_000L

internal fun ContentResolver.saveInGallery(bitmap: Bitmap, name: String, album: String) {
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, name)
        put(MediaStore.Images.Media.MIME_TYPE, CardMediaRepository.MIME)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(MediaStore.Images.Media.RELATIVE_PATH,
                "${Environment.DIRECTORY_PICTURES}/$album")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        } else {
            @Suppress("DEPRECATION")
            put(MediaStore.Images.Media.DATA,
                File(legacyGallery(album), name).absolutePath)
        }
    }

    val uri = insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        ?: throw IOException("Insert failed")
    var complete = false

    try {
        writeImage(bitmap, uri)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val published = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }

            if (update(uri, published, null, null) != 1) throw IOException("Publish failed")
        }

        complete = true
    } finally {
        if (!complete) delete(uri, null, null)
    }
}

internal fun shareFile(folder: File, bitmap: Bitmap, chapter: Int?): File {
    var file = File(folder, CardMediaRepository.filename(chapter))

    try {
        file.outputStream().use { encode(bitmap, it) }

        if (file.length() <= SHARE_LIMIT) return file

        val jpeg = File(folder, "${file.nameWithoutExtension}.jpg")
        file.delete()
        file = jpeg
        file.outputStream().use(bitmap::writeJpeg)

        return file
    } catch (failure: IOException) {
        file.delete()

        throw failure
    }
}

@Suppress("DEPRECATION")
private fun legacyGallery(folderName: String): File {
    val folder = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), folderName)

    if (!folder.isDirectory && !folder.mkdirs()) throw IOException("Pictures directory unavailable")

    return folder
}

internal fun ContentResolver.writeImage(bitmap: Bitmap, uri: Uri) {
    val stream = openOutputStream(uri) ?: throw IOException("Image stream unavailable")
    stream.use { encode(bitmap, it) }
}

internal fun Bitmap.writeJpeg(stream: OutputStream) {
    if (!compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, stream)) throw IOException("Image encoding failed")
}

private fun encode(bitmap: Bitmap, stream: OutputStream) {
    if (!bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, stream)) throw IOException("Image encoding failed")
}
