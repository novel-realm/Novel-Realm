package com.novelrealm.mobile.feature.quote.gallery.export

import android.content.Intent
import android.net.Uri
import com.novelrealm.mobile.core.data.cardprint.thumbnail.QuoteThumbnails
import com.novelrealm.mobile.core.data.cardprint.thumbnail.printRequest
import com.novelrealm.mobile.core.data.cardprint.thumbnail.shareQuote
import com.novelrealm.mobile.core.data.quotecard.CardMediaRepository
import com.novelrealm.mobile.core.data.quotecard.CardShipment
import com.novelrealm.mobile.core.network.resolveImageUrl
import com.novelrealm.mobile.feature.quote.gallery.viewer.GalleryItem
import java.io.IOException

/**
 * What leaves the viewer: a card, every page at its full size from its author's design, or an image, to the share
 * sheet or to the gallery of the phone.
 */
internal class GalleryExport(private val media: CardMediaRepository, private val thumbnails: QuoteThumbnails) {
    /** The share sheet of [item], null when it could not be prepared. */
    suspend fun share(item: GalleryItem): Intent? = when (item) {
        is GalleryItem.Card -> media.shareQuote(thumbnails, item.source(), item.signature)
        is GalleryItem.Image -> attempt { shipment(item)?.let { media.share(it) } }
    }

    /** Saves [item] in the gallery, or in the [document] chosen on Android 8 and 9; false when it could not. */
    suspend fun save(item: GalleryItem, document: Uri?): Boolean = attempt {
        shipment(item)?.let { media.save(it.pages, it.chapter, document) } != null
    } == true

    /** The share sheet of every item of a post at once, its card or all its images; null when one could not be. */
    suspend fun shareAll(items: List<GalleryItem>): Intent? = attempt { bundle(items)?.let { media.share(it) } }

    /** Saves every item of a post in the gallery; false when one could not be prepared or written. */
    suspend fun saveAll(items: List<GalleryItem>): Boolean = attempt {
        bundle(items)?.let { media.save(it.pages, it.chapter, null) } != null
    } == true

    private suspend fun bundle(items: List<GalleryItem>): CardShipment? {
        val shipments = items.map { shipment(it) ?: return null }

        return shipments.firstOrNull()?.copy(pages = shipments.flatMap { it.pages })
    }

    private suspend fun shipment(item: GalleryItem): CardShipment? = when (item) {
        is GalleryItem.Card -> thumbnails.shipment(request(item, 0))
        is GalleryItem.Image -> resolveImageUrl(item.url)?.let { media.image(it, enlarge = false) }
            ?.let { CardShipment(listOf(it), null, "") }
    }

    private suspend fun <T> attempt(block: suspend () -> T): T? = try {
        block()
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    }

    companion object {
        /** The print of [card], [width] pixels wide, from the design of its author. */
        fun request(card: GalleryItem.Card, width: Int) = card.source().printRequest(card.signature, width)
    }
}
