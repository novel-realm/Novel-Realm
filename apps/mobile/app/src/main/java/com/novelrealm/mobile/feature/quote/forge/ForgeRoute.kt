package com.novelrealm.mobile.feature.quote.forge

import androidx.navigation3.runtime.NavKey
import com.novelrealm.mobile.core.data.communitybook.bookRefJson
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.data.passage.CardSource
import com.novelrealm.mobile.core.data.quotecard.QuoteCard
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * La Forge, the editor of a quote card. [passage] is the JSON of a [CardPassage] and [design] that of the card the
 * server keeps, which the forge opens on when this device has none.
 */
@Serializable
data class ForgeRoute(
    val passage: String,
    val quoteId: Long? = null,
    val postId: Long? = null,
    val design: String? = null,
) : NavKey {
    companion object {
        fun from(source: CardSource): ForgeRoute = ForgeRoute(
            bookRefJson.encodeToString(source.passage), source.quoteId, source.postId,
            design = source.design?.let { Json.encodeToString(QuoteCard.serializer(), it) },
        )
    }
}

data class ForgeNavigation(val onBack: () -> Unit, val onOpenPost: (Long) -> Unit,
    val onCompose: (Long, CardPassage) -> Unit)
