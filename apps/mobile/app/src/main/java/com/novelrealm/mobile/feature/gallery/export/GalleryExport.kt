package com.novelrealm.mobile.feature.gallery.export

import android.content.Intent
import android.net.Uri
import com.novelrealm.mobile.core.data.card.prints.media.CardMediaRepository
import com.novelrealm.mobile.core.data.card.prints.media.CardShipment
import com.novelrealm.mobile.core.data.card.prints.media.mediaOrNull
import com.novelrealm.mobile.core.network.resolveImageUrl
import com.novelrealm.mobile.feature.gallery.viewer.GalleryItem

/** What leaves the viewer: images at their full size, to the share sheet or to the gallery of the phone. */
internal class GalleryExport(private val media: CardMediaRepository) {
    /** The share sheet of all the [items] at once, null when one could not be prepared. */
    suspend fun share(items: List<GalleryItem>): Intent? = mediaOrNull { bundle(items)?.let { media.share(it) } }

    /** Saves the [items] in the gallery, or in the [document] chosen on Android 8 and 9; false when it could not. */
    suspend fun save(items: List<GalleryItem>, document: Uri?): Boolean = mediaOrNull {
        bundle(items)?.let { media.save(it.pages, it.chapter, document) } != null
    } == true

    private suspend fun bundle(items: List<GalleryItem>): CardShipment? {
        val images = items.map { item ->
            resolveImageUrl(item.url)?.let { media.image(it, enlarge = false) } ?: return null
        }

        return CardShipment(images, null, "").takeIf { images.isNotEmpty() }
    }
}
