package com.novelrealm.mobile.feature.forge.editor

import androidx.navigation3.runtime.NavKey
import com.novelrealm.mobile.core.data.communitybook.bookRefJson
import com.novelrealm.mobile.core.data.passage.CardSource
import com.novelrealm.mobile.feature.forge.frame.FORGE_OPENS
import kotlinx.serialization.Serializable

/**
 * La Forge, open on a [passage], the JSON of a CardPassage. [card] is that of the print the server keeps for it. An
 * editor that [grows] comes out of the small card of the page under it instead of sliding in.
 */
@Serializable
data class ForgeRoute(val passage: String, val quoteId: Long? = null, val card: String? = null,
    val grows: Boolean = false) : NavKey {
    /** The milliseconds for which the page it grows out of stays in sight under it. */
    val opensOver: Int get() = if (grows) FORGE_OPENS else 0

    companion object {
        fun from(source: CardSource, grows: Boolean = false): ForgeRoute = ForgeRoute(
            bookRefJson.encodeToString(source.passage),
            source.quoteId,
            source.print?.let { bookRefJson.encodeToString(it) },
            grows,
        )
    }
}

data class ForgeNavigation(val onBack: () -> Unit, val onShare: (CardSource) -> Unit, val grows: Boolean)
