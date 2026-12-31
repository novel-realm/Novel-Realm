package com.novelrealm.mobile.core.data.card.store.cards

import com.novelrealm.mobile.core.data.card.dressing.wear
import com.novelrealm.mobile.core.data.card.prints.styles.StyleBook
import com.novelrealm.mobile.core.data.card.recipe.CardColor
import com.novelrealm.mobile.core.data.card.recipe.CardLook
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardStyle
import kotlinx.serialization.Serializable

@Serializable
internal data class CardSettings(
    val last: CardLook? = null,
    val recent: List<CardColor> = emptyList(),
    val marked: Boolean = false,
) {
    fun preferences(book: StyleBook): CardPreferences {
        val first = book.styles.firstOrNull { it.first }
        val style = first?.look ?: last ?: CardStyle.GREAT_SKY.look
        val start = CardRecipe().wear(style, first?.painting)

        return CardPreferences(last, start, recent, marked)
    }

    fun picked(color: CardColor): CardSettings =
        if (color.picked) copy(recent = (listOf(color) + (recent - color)).take(RECENT_COLORS)) else this

    companion object {
        const val RECENT_COLORS = 7
    }
}
