package com.novelrealm.mobile.core.data.card.store.cards

import com.novelrealm.mobile.core.data.card.dressing.forPassage
import com.novelrealm.mobile.core.data.card.recipe.CardColor
import com.novelrealm.mobile.core.data.card.recipe.CardGround
import com.novelrealm.mobile.core.data.card.recipe.CardLook
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardStyle
import com.novelrealm.mobile.core.data.card.recipe.GroundWire
import kotlinx.serialization.Serializable

/** The local [photo] and the effect to restore after hiding a picture stay outside the portable recipe. */
@Serializable
data class CardDraft(
    val recipe: CardRecipe,
    val photo: String? = null,
    @Serializable(GroundWire::class) val lastPicture: CardGround = CardGround.COVER,
) {
    internal fun forPassage(passage: String): CardDraft {
        val words = recipe.words.forPassage(passage)

        return if (words === recipe.words) this else copy(recipe = recipe.copy(words = words))
    }
}

data class CardPreferences(
    val last: CardLook? = null,
    val start: CardRecipe = CardRecipe(CardStyle.GREAT_SKY.look),
    val recent: List<CardColor> = emptyList(),
    val marked: Boolean = false,
)
