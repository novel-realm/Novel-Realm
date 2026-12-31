package com.novelrealm.mobile.core.data.card.dressing

import com.novelrealm.mobile.core.data.card.recipe.CardColor
import com.novelrealm.mobile.core.data.card.recipe.CardFrame
import com.novelrealm.mobile.core.data.card.recipe.CardGround
import com.novelrealm.mobile.core.data.card.recipe.CardLook
import com.novelrealm.mobile.core.data.card.recipe.CardMatter
import com.novelrealm.mobile.core.data.card.recipe.CardPicture
import com.novelrealm.mobile.core.data.card.recipe.CardPlace
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.PictureSource

/** The card on another [ground] keeps the picture's framing. The renderer clips it to the new shape. */
internal fun CardRecipe.onto(ground: CardGround, style: CardLook): CardRecipe =
    copy(look = look.onto(ground, style))

/**
 * A painting carries the colours chosen by hand onto its ground. A cover or photo replacing a picture starts
 * with the colours of the style again.
 */
internal fun CardRecipe.picturing(picture: CardPicture, ground: CardGround, style: CardLook): CardRecipe {
    if (look.ground.pictured && picture.source == PictureSource.COVER && this.picture.source == picture.source) {
        return copy(picture = this.picture.copy(chosen = true))
    }

    val next = when {
        !look.ground.pictured -> look.onto(ground, style)
        picture.source == PictureSource.PAINTING -> look.onto(look.ground, style)
        else -> look.copy(
            ink = if (look.ink == style.ink) look.ink else CardColor.AUTO,
            tint = if (look.tint == style.tint) look.tint else CardColor.AUTO,
            place = CardPlace.AUTO,
        )
    }

    return copy(picture = picture.copy(chosen = true, zoom = this.picture.zoom), look = next)
}

/**
 * The look on another [ground]: what makes the [style] stays, the page around the words, the strips, the window and
 * the marks, and so does a colour chosen by hand.
 */
internal fun CardLook.onto(ground: CardGround, style: CardLook): CardLook = copy(
    ground = ground,
    tint = tintOnto(ground, style),
    matter = matterOnto(ground, style),
    frame = when {
        ground == CardGround.ETCHING -> CardFrame.NONE
        this.ground == CardGround.ETCHING && frame == CardFrame.NONE -> style.frame
        else -> frame
    },
    align = alignFor(voice),
    place = if (ground.placesStyle && !style.ground.pictured) style.place else CardPlace.AUTO,
    split = null,
)

private val CardGround.placesStyle: Boolean get() = !pictured && this != CardGround.HORIZON

/** A colour chosen by hand stays wherever it shows; that of the style follows its sheet. */
private fun CardLook.tintOnto(next: CardGround, style: CardLook): CardColor = when {
    tint != style.tint && tint != CardColor.AUTO -> tint
    next.full -> CardColor.AUTO
    !style.ground.pictured && style.tint != CardColor.AUTO -> sheetOnto(next, style.tint)
    ground.pictured || next.pictured -> CardColor.AUTO
    else -> tint
}

/** The colour of the [sheet] a style is made on, taken back wherever it shows and let go elsewhere. */
private fun CardLook.sheetOnto(next: CardGround, sheet: CardColor): CardColor = when {
    next.pictured -> if (ground.full) sheet else tint
    next != CardGround.PLAIN -> CardColor.AUTO
    ground == CardGround.PLAIN -> tint
    else -> sheet
}

/** Paper and cloth leave under a picture that covers the card, and come back with the sheet of their style. */
private fun CardLook.matterOnto(next: CardGround, style: CardLook): CardMatter = when {
    next.full && matter.surface -> CardMatter.SMOOTH
    ground.full && !next.full && matter == CardMatter.SMOOTH && style.matter.surface -> style.matter
    else -> matter
}
