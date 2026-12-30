package com.novelrealm.mobile.core.data.card.prints.image

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.card.prints.delivery.PrintDelivery
import com.novelrealm.mobile.core.data.card.prints.media.CardMediaRepository
import com.novelrealm.mobile.core.data.card.prints.media.CardPhotos
import com.novelrealm.mobile.core.data.card.prints.media.CardRenderer
import com.novelrealm.mobile.core.data.card.prints.media.CardShipment
import com.novelrealm.mobile.core.data.card.store.cards.CardDraft
import com.novelrealm.mobile.core.data.card.store.files.CardDisk
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.network.dataOrNull
import com.novelrealm.mobile.core.network.resolveImageUrl
import com.novelrealm.mobile.core.network.safeApiCall

class CardPrints internal constructor(
    private val disk: CardDisk,
    private val media: CardMediaRepository,
    private val photos: CardPhotos,
    private val renderer: CardRenderer,
    private val delivery: PrintDelivery,
) {
    /** Renders an attachment without changing the card of its quote. */
    suspend fun print(passage: CardPassage, draft: CardDraft) = renderer.print(passage, draft)

    /** A null success is a plain quote. A failure keeps the attachment in the outbox. */
    suspend fun ensure(quoteId: Long, print: CardPrint?) = delivery.ensure(quoteId, print)

    fun picture(print: CardPrint): Any? {
        if (!disk.active) return null

        return print.local?.let(disk.files::image) ?: resolveImageUrl(print.imageUrl)
    }

    suspend fun pictures(passage: CardPassage, draft: CardDraft) =
        safely { renderer.pictures(passage, draft) }

    fun subject(passage: CardPassage) = renderer.subject(passage)

    suspend fun importPhoto(uri: Uri) = safely { photos.pick(uri) }

    internal suspend fun <T> prepare(block: () -> T): T = media.prepare(block)

    /** Saves the picture of [print]; says why when it is not on this phone and cannot be read, or cannot be written. */
    suspend fun download(print: CardPrint, document: Uri?): UiText? {
        val bitmap = safely { bitmap(print) } ?: return UiText.Resource(R.string.error_network_unreachable_message)
        val saved = safely { media.save(listOf(bitmap), null, document) }

        return if (saved == null) UiText.Resource(R.string.ui_image_download_failed_message) else null
    }

    suspend fun share(print: CardPrint, caption: String): Intent? = safely {
        val bitmap = bitmap(print) ?: return@safely null

        media.share(CardShipment(listOf(bitmap), null, caption))
    }

    /** Keeps the original size for export. A preview is decoded to fit the long edge of the card. */
    suspend fun bitmap(print: CardPrint, previewWidth: Int? = null): Bitmap? = safely {
        val source = picture(print) ?: return@safely null

        if (previewWidth == null) media.image(source, enlarge = false)
        else media.image(source, side = previewWidth * print.height / print.width)
    }

    private suspend fun <T> safely(action: suspend () -> T): T? = try {
        safeApiCall(action).dataOrNull()?.takeIf { disk.active }
    } catch (_: SecurityException) {
        null
    }
}
