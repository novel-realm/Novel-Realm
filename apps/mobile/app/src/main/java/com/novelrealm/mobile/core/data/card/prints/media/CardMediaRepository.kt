package com.novelrealm.mobile.core.data.card.prints.media

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import coil3.size.Precision
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.image.softwareImage
import com.novelrealm.mobile.core.data.language.localized
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** A card or the images selected in the gallery, with the text that travels alongside them. */
data class CardShipment(val pages: List<Bitmap>, val chapter: Int?, val caption: String)

class CardMediaRepository(
    private val context: Context,
    private val worker: CoroutineDispatcher,
) {
    /** Read at each use in the app's chosen language, so a card is worded like the screen that makes it. */
    val resources: Resources get() = context.localized().resources

    suspend fun <T> prepare(block: () -> T): T = withContext(worker) { block() }

    /** An image fitted in [side] pixels. With [enlarge] disabled, a download keeps its original size when smaller. */
    suspend fun image(data: Any, enlarge: Boolean = true, side: Int = IMAGE_SIDE): Bitmap? {
        val precision = if (enlarge) Precision.EXACT else Precision.INEXACT

        return context.softwareImage(data, side, precision)
    }

    suspend fun share(shipment: CardShipment): Intent = prepare {
        val folder = shareFolder()
        val uris = shipment.pages.map { uriOf(shareFile(folder, it, shipment.chapter)) }
        val mime = if (uris.all { it.toString().endsWith(".png") }) MIME else "image/*"
        val send = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.single())
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        }

        send.setType(mime).putExtra(Intent.EXTRA_TEXT, shipment.caption).apply {
            clipData = ClipData.newUri(context.contentResolver, resources.getString(R.string.ui_card_clipboard_label),
                uris.first()).apply {
                    uris.drop(1).forEach { addItem(ClipData.Item(it)) }
                }

            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        Intent.createChooser(send, null)
    }

    /** Every page in the gallery, or the first page in the [document] the reader chose on Android 8 and 9. */
    suspend fun save(pages: List<Bitmap>, chapter: Int?, document: Uri?) = prepare {
        if (document == null) {
            val album = resources.getString(R.string.app_name)
            pages.forEach { context.contentResolver.saveInGallery(it, filename(chapter), album) }
        } else {
            context.contentResolver.writeImage(pages.first(), document)
        }
    }

    private fun shareFolder(): File {
        val folder = File(context.cacheDir, "quote-cards").apply { mkdirs() }
        val expires = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(2)
        folder.listFiles()?.filter { it.lastModified() < expires }?.forEach { it.delete() }

        return folder
    }

    private fun uriOf(file: File): Uri = FileProvider.getUriForFile(context, "${context.packageName}.cards", file)

    companion object {
        const val MIME = "image/png"
        private const val IMAGE_SIDE = 1920

        fun filename(chapter: Int?): String =
            "novel-realm-${chapter?.let { "ch$it-" }.orEmpty()}${UUID.randomUUID()}.png"
    }
}

internal suspend fun <T> mediaOrNull(action: suspend () -> T): T? = try {
    action()
} catch (_: IOException) {
    null
} catch (_: SecurityException) {
    null
}
