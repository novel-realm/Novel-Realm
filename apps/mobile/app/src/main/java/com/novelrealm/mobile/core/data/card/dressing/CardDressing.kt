package com.novelrealm.mobile.core.data.card.dressing

import com.novelrealm.mobile.core.data.card.recipe.CARD_WIDTH
import com.novelrealm.mobile.core.data.card.recipe.CardAlign
import com.novelrealm.mobile.core.data.card.recipe.CardDecor
import com.novelrealm.mobile.core.data.card.recipe.CardLook
import com.novelrealm.mobile.core.data.card.recipe.CardMatter
import com.novelrealm.mobile.core.data.card.recipe.CardMoves
import com.novelrealm.mobile.core.data.card.recipe.CardPicture
import com.novelrealm.mobile.core.data.card.recipe.CardPlace
import com.novelrealm.mobile.core.data.card.recipe.CardRatio
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardVoice
import com.novelrealm.mobile.core.data.card.recipe.PictureSource
import kotlin.math.roundToInt

/**
 * Apply [style] before the visible picture, just as if the member had picked it last. A hidden choice waits for a
 * pictured style. Without a choice, the style supplies its [painting] or the novel's cover.
 */
internal fun CardRecipe.wear(style: CardLook, painting: String? = null): CardRecipe {
    val dressed = copy(look = style, words = words.copy(unmarked = false), moved = CardMoves())

    return when {
        showsChoice -> dressed.picturing(picture, look.ground, style)
        picture.chosen || picture.painting == painting -> dressed
        painting == null -> dressed.copy(picture = CardPicture())
        else -> dressed.copy(picture = CardPicture(PictureSource.PAINTING, painting, chosen = false))
    }
}

private val CardRecipe.showsChoice: Boolean get() = picture.chosen && look.ground.pictured

/** Whether the look is just that of [style], whichever of the two it goes by. */
private fun CardLook.like(style: CardLook): Boolean = copy(style = style.style) == style

/** A picture, its framing and the adjustments the style makes for it do not make a new style. */
internal fun CardRecipe.still(style: CardLook): Boolean =
    look.like(style) || showsChoice && look.like(wear(style).look)

/** Whether the look comes from [style]; a style that is a way of showing the picture ends with its ground. */
internal fun CardLook.wears(style: CardLook): Boolean =
    this.style == style.style && (ground == style.ground || !style.ground.pictured || style.decor != CardDecor.NONE)

// The renderer clips the visible position, but a print carries the accumulated drag offsets.
internal fun CardMoves.withinPrint(): CardMoves {
    val height = CardRatio.STORY.height

    return CardMoves(
        textX.coerceIn(-CARD_WIDTH, CARD_WIDTH), textY.coerceIn(-height, height),
        creditX.coerceIn(-CARD_WIDTH, CARD_WIDTH), creditY.coerceIn(-height, height),
    )
}

/** The card in another shape, what a finger moved keeping its share of the height. */
internal fun CardRecipe.reshaped(ratio: CardRatio): CardRecipe {
    val growth = ratio.height.toFloat() / this.ratio.height

    return copy(
        ratio = ratio,
        moved = moved.copy(
            textY = (moved.textY * growth).roundToInt(),
            creditY = (moved.creditY * growth).roundToInt(),
        ).withinPrint(),
    )
}

/** Another voice, in its own weight: the poster one speaks in capitals and alone sets wide lines. */
internal fun CardLook.voiced(voice: CardVoice): CardLook = copy(
    voice = voice,
    capitals = voice == CardVoice.POSTER,
    italic = false,
    bold = false,
    align = alignFor(voice),
)

/**
 * Another decor. The shade a [style] puts on the picture behind its window leaves and comes back with it; one set by
 * hand stays.
 */
internal fun CardLook.decorated(decor: CardDecor, style: CardLook): CardLook = copy(
    decor = decor,
    dim = if (dim != null && dim != style.dim) dim else style.dim.takeIf { decor.window },
    align = if (align == CardAlign.WIDE || decor == CardDecor.DROP_CAP) CardAlign.LEFT else align,
    place = when {
        decor == CardDecor.PAGE -> CardPlace.MIDDLE
        decor.window -> CardPlace.BOTTOM
        else -> CardPlace.AUTO
    },
)

/** Another matter, the strength set by hand kept from one to the next. */
internal fun CardLook.textured(matter: CardMatter): CardLook = copy(
    matter = matter,
    matterStrength = if (this.matter == CardMatter.SMOOTH) CardLook.MATTER_STRENGTH else matterStrength,
)

internal fun CardLook.alignFor(voice: CardVoice): CardAlign =
    if (align == CardAlign.WIDE && voice != CardVoice.POSTER) CardAlign.LEFT else align
