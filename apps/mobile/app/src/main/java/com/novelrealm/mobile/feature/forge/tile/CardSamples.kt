package com.novelrealm.mobile.feature.forge.tile

import com.novelrealm.mobile.core.data.card.recipe.CardAlign
import com.novelrealm.mobile.core.data.card.recipe.CardColor
import com.novelrealm.mobile.core.data.card.recipe.CardCredits
import com.novelrealm.mobile.core.data.card.recipe.CardDecor
import com.novelrealm.mobile.core.data.card.recipe.CardGround
import com.novelrealm.mobile.core.data.card.recipe.CardLook
import com.novelrealm.mobile.core.data.card.recipe.CardMatter
import com.novelrealm.mobile.core.data.card.recipe.CardMoves
import com.novelrealm.mobile.core.data.card.recipe.CardPicture
import com.novelrealm.mobile.core.data.card.recipe.CardPlace
import com.novelrealm.mobile.core.data.card.recipe.CardRatio
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.hushed
import com.novelrealm.mobile.core.data.card.store.cards.CardDraft

private const val SAMPLE_STRENGTH = 80
private const val SAMPLE_SHADE = 30
private const val SMALL_WORDS = 0.8f

/** The card on a tile: its sentence and its look, without what the member set by hand on it. */
internal fun CardDraft.sample(recipe: CardRecipe = this.recipe): CardDraft = copy(
    recipe = recipe.copy(
        look = recipe.look.copy(size = if (recipe.look.hushed) SMALL_WORDS else 1f),
        ratio = CardRatio.PORTRAIT,
        words = recipe.words.copy(marks = emptyList()),
        credits = recipe.credits.copy(note = ""),
        moved = CardMoves(),
    ),
)

/** A decor alone around the words, which stand in the middle. */
internal fun CardDraft.sample(decor: CardDecor): CardDraft {
    val look = recipe.look.copy(decor = decor, align = CardAlign.LEFT, place = CardPlace.MIDDLE)
    val silent = CardCredits(title = false, chapter = false)

    return sample(recipe.copy(look = look, credits = if (decor == CardDecor.DROP_CAP) silent else recipe.credits))
}

/** A picture alone, as large as the card. */
internal fun CardDraft.sample(picture: CardPicture): CardDraft =
    copy(recipe = CardRecipe(CardLook(ground = CardGround.COVER, dim = 0), picture = picture))

/** A matter over the picture of the card, or over its colour where the picture would hide it. */
internal fun CardDraft.sample(matter: CardMatter): CardDraft {
    val pictured = recipe.look.ground.pictured
    val look = CardLook(
        ground = if (pictured && !matter.surface) CardGround.COVER else CardGround.PLAIN,
        tint = if (matter.surface || matter == CardMatter.SMOOTH) recipe.look.tint else CardColor.DEEP,
        dim = if (pictured) SAMPLE_SHADE else null,
        matter = matter,
        matterStrength = SAMPLE_STRENGTH,
    )

    return copy(recipe = CardRecipe(look, picture = recipe.picture.copy(panX = null, panY = null, zoom = 0)))
}
