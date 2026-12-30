package com.novelrealm.mobile.core.data.card.recipe

import com.novelrealm.mobile.core.data.card.recipe.CardLook as Look

/** The styles of the app, in the order of their list. */
enum class CardStyle(val look: Look) {
    GREAT_SKY(Look("great-sky", CardGround.COVER)),
    PAGE(Look("page", tint = CardColor.PAPER, decor = CardDecor.PAGE, place = CardPlace.MIDDLE)),
    ETCHING(Look("etching", CardGround.ETCHING, voice = CardVoice.ELEGANT, signature = CardSignature.ENDS)),
    MONOCHROME(Look("monochrome", CardGround.MONOCHROME, voice = CardVoice.POSTER, capitals = true)),
    ANNOTATED(
        Look(
            "annotated", tint = CardColor.PAPER, matter = CardMatter.PAPER, place = CardPlace.MIDDLE,
            selfMarks = true,
        ),
    ),
    HALF(
        Look(
            "half", CardGround.HALF, voice = CardVoice.MODERN, signature = CardSignature.ENDS,
            place = CardPlace.TOP,
        ),
    ),
    POSTER(
        Look(
            "poster", tint = CardColor.KEY, voice = CardVoice.POSTER, capitals = true, align = CardAlign.WIDE,
            place = CardPlace.TOP, signature = CardSignature.ENDS,
        ),
    ),
    SYSTEM(
        Look(
            "system", CardGround.COVER, dim = 45, decor = CardDecor.RELIC, place = CardPlace.BOTTOM,
            signature = CardSignature.CENTER,
        ),
    ),
    STRIPS(Look("strips", CardGround.COVER, decor = CardDecor.STRIPS)),
    BOOK(Look("book", CardGround.BOOK, voice = CardVoice.ELEGANT, place = CardPlace.TOP)),
    SILENCE(
        Look(
            "silence", CardGround.GLOW, glow = CardGlow.FLOOR, voice = CardVoice.TENDER, size = .68f,
            place = CardPlace.MIDDLE,
        ),
    );

    val id: String get() = look.style

    companion object {
        fun of(id: String): CardStyle? = entries.find { it.id == id }
    }
}

/** Whether few words stand small, as Silence sets them; a kept copy of it goes by a name of its own. */
val Look.hushed: Boolean
    get() = style == CardStyle.SILENCE.id || glow == CardGlow.FLOOR && voice == CardVoice.TENDER
