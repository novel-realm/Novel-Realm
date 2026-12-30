package com.novelrealm.mobile.feature.card

import androidx.navigation3.runtime.NavKey
import com.novelrealm.mobile.core.data.communitybook.CommunityBook
import com.novelrealm.mobile.core.data.communitybook.bookRefJson
import com.novelrealm.mobile.core.data.passage.CardSource
import com.novelrealm.mobile.core.data.card.shown.CardOrigin
import com.novelrealm.mobile.core.data.card.shown.ShownCard
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer

private val CARDS = ListSerializer(ShownCard.serializer())

/** One card in full, or those of a profile, which a swipe goes through: the JSON of [cards] and the [index] opened. */
@Serializable
data class CardRoute(val cards: String, val index: Int = 0) : NavKey {
    internal fun shown(): List<ShownCard> = bookRefJson.decodeFromString(CARDS, cards)

    /**
     * The route once the member deleted their quote [id], with the page [index] shown then: its live card is gone,
     * while a post or a message keeps its own. Null when nothing is left to show.
     */
    fun withoutQuote(id: Long, index: Int?): CardRoute? {
        val before = shown()
        val left = before.filterNot { it.origin == CardOrigin.Quote(id) }

        if (left.size == before.size) return this

        val page = index ?: this.index
        val gone = before.take(page).count { it.origin == CardOrigin.Quote(id) }

        return left.takeIf { it.isNotEmpty() }?.let { of(it, page - gone) }
    }

    companion object {
        fun of(cards: List<ShownCard>, index: Int = 0) =
            CardRoute(bookRefJson.encodeToString(CARDS, cards), index.coerceIn(0, maxOf(0, cards.lastIndex)))
    }
}

/**
 * Where a card leads: back, to its passage, to La Forge for the member's own, to the sheet that shares any card.
 * [covered] says whether another screen stands over this one, or comes.
 */
data class CardNavigation(
    val onBack: () -> Unit,
    val onOpenNovel: (CommunityBook) -> Unit,
    val onCustomize: (CardSource) -> Unit,
    val onShare: (ShownCard) -> Unit,
    val onMember: (Long) -> Unit,
    val onPage: (Int) -> Unit = {},
    val covered: () -> Boolean = { false },
)
