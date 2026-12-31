package com.novelrealm.mobile.core.data.card.prints.export

import android.content.Intent
import android.net.Uri
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.data.card.prints.image.CardPrints
import com.novelrealm.mobile.core.data.card.prints.media.CardMediaRepository
import com.novelrealm.mobile.core.data.card.prints.media.CardShipment
import com.novelrealm.mobile.core.data.card.prints.media.mediaOrNull
import com.novelrealm.mobile.core.data.card.shown.PlainCards
import com.novelrealm.mobile.core.data.card.shown.face
import com.novelrealm.mobile.core.data.passage.CardSource
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.card.picture.PlainCard
import java.io.IOException

/** What leaves the app of any quote: the picture of its card, or its plain card when it has none. */
class CardExport internal constructor(private val prints: () -> CardPrints, private val plain: PlainCards,
    private val media: CardMediaRepository) {

    /** The share sheet of the phone on the picture, with the words as its caption; null when it could not be made. */
    suspend fun share(card: CardSource): Intent? {
        val print = card.print ?: return mediaOrNull { media.share(shipment(card)) }

        return prints().share(print, caption(card))
    }

    /** Saves the picture in the gallery, or in the [document] chosen on Android 8 and 9; says why when it could not. */
    suspend fun download(card: CardSource, document: Uri?): UiText? {
        card.print?.let { return prints().download(it, document) }

        val saved = mediaOrNull { shipment(card).let { media.save(it.pages, it.chapter, document) } }

        return if (saved == null) UiText.Resource(R.string.ui_image_download_failed_message) else null
    }

    private suspend fun shipment(card: CardSource): CardShipment {
        val face = card.face
        val picture = plain.draw(PlainCard(face), CardPrint.WIDTH)
            ?: plain.draw(PlainCard(face.copy(cover = null)), CardPrint.WIDTH)
            ?: throw IOException("The card cannot be drawn")

        return CardShipment(listOf(picture), card.passage.chapter, caption(card))
    }

    private fun caption(card: CardSource): String {
        val reference = card.passage.reference.resolve(media.resources)
        val words = card.excerpt ?: return reference

        return media.resources.getString(R.string.ui_card_share_caption, words, reference)
    }
}
