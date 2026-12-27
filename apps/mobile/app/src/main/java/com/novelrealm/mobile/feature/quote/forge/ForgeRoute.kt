package com.novelrealm.mobile.feature.quote.forge

import android.graphics.Bitmap
import androidx.navigation3.runtime.NavKey
import com.novelrealm.mobile.core.data.cardprint.thumbnail.QuoteThumbnails
import com.novelrealm.mobile.core.data.cardprint.thumbnail.ThumbnailRequest
import com.novelrealm.mobile.core.data.communitybook.bookRefJson
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.data.passage.CardSource
import com.novelrealm.mobile.core.data.quotecard.CardMediaRepository
import com.novelrealm.mobile.core.data.quotecard.QuoteCard
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * La Forge, the editor of a quote card. [passage] is the JSON of a [CardPassage] and [anchor] the JSON of the
 * `CreateQuoteRequest` the forge posts itself when it opens on a selection of the reader. [design] is
 * the JSON of the card the server keeps, which the forge opens on when this device has none.
 */
@Serializable
data class ForgeRoute(
    val passage: String,
    val quoteId: Long? = null,
    val postId: Long? = null,
    val chapterId: Long? = null,
    val anchor: String? = null,
    val design: String? = null,
) : NavKey {
    companion object {
        fun from(source: CardSource): ForgeRoute = ForgeRoute(
            bookRefJson.encodeToString(source.passage), source.quoteId, source.postId, source.chapterId,
            source.anchor?.let { Json.encodeToString(it) },
            design = source.design?.let { Json.encodeToString(QuoteCard.serializer(), it) },
        )
    }
}

data class ForgeNavigation(val onBack: () -> Unit, val onOpenPost: (Long) -> Unit,
    val onCompose: (Long, CardPassage) -> Unit) {
    companion object {
        /**
         * Prints a card as its author designed it, signed by their pseudo: the one saved on this device when the
         * [account] is theirs, else the design the server keeps, carried by the [CardSource], else the default card.
         */
        fun sourcePrinter(media: CardMediaRepository, account: String?): suspend (CardSource, String?, Int) -> Bitmap? {
            val thumbnails = QuoteThumbnails.create(media, account)

            return { source, signature, width ->
                thumbnails.print(ThumbnailRequest(source.passage, width, signature, source.quoteId,
                    design = source.design, photoUrl = source.photoUrl))
            }
        }
    }
}
