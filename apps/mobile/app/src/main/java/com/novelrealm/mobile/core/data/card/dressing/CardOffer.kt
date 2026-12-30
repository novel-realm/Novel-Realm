package com.novelrealm.mobile.core.data.card.dressing

import com.novelrealm.mobile.core.data.card.recipe.CardAlign
import com.novelrealm.mobile.core.data.card.recipe.CardDecor
import com.novelrealm.mobile.core.data.card.recipe.CardGround
import com.novelrealm.mobile.core.data.card.recipe.CardLook
import com.novelrealm.mobile.core.data.card.recipe.CardMatter
import com.novelrealm.mobile.core.data.card.recipe.CardPlace
import com.novelrealm.mobile.core.data.card.recipe.CardStyle
import com.novelrealm.mobile.core.data.card.recipe.CardVoice

private const val DROP_CAP_LENGTH = 60

/** What a novel and the letters of a sentence allow: no book without a cover, and only the voices that have them. */
internal data class CardLimits(val covered: Boolean = true, val voices: List<CardVoice> = CardVoice.entries) {
    val styles: List<CardStyle> get() = CardStyle.entries.filter(::allows)

    fun allows(style: CardStyle): Boolean = covered || style.look.ground != CardGround.BOOK

    /** The look in its own voice, or in one that has the letters, and on a picture where there is no book to show. */
    fun dress(look: CardLook): CardLook {
        val shown = if (covered || look.ground != CardGround.BOOK) look else look.copy(ground = CardGround.COVER)

        return if (shown.voice in voices) shown else shown.voiced(voices.firstOrNull() ?: CardVoice.ROMAN)
    }
}

/** What the tools offer for a card: only what its look, its words and its novel leave open. */
internal class CardOffer(private val look: CardLook, sentence: String, limits: CardLimits) {
    private val ground = look.ground

    val grounds: List<CardGround> =
        CardGround.entries.filter { it.pictured == ground.pictured && (limits.covered || it != CardGround.BOOK) }

    /** Whether the shade and the blur of the picture are set by hand. */
    val shaded: Boolean = ground == CardGround.COVER

    /** Whether the picture and the sheet share the height. */
    val split: Boolean = ground == CardGround.FADE || ground == CardGround.HALF || ground == CardGround.ETCHING

    /** Whether the colour of the ground shows. */
    val tinted: Boolean = ground != CardGround.COVER

    val matters: List<CardMatter> = CardMatter.entries.filterNot { it.surface && ground.full }

    /** An etching brings its own frame. */
    val framed: Boolean = ground != CardGround.ETCHING

    val aligns: List<CardAlign> = when (look.decor) {
        CardDecor.PAGE -> emptyList()
        CardDecor.NONE -> CardAlign.entries
        else -> CardAlign.entries - CardAlign.WIDE
    }

    val places: List<CardPlace> = if (placed) CardPlace.entries - CardPlace.AUTO else emptyList()

    val decors: List<CardDecor> =
        CardDecor.entries.filter { it != CardDecor.DROP_CAP || sentence.length >= DROP_CAP_LENGTH }

    /** Whether the decor has a colour of its own. */
    val accented: Boolean = look.decor in decors && look.decor != CardDecor.NONE && look.decor != CardDecor.PAGE

    /** Some grounds, and the page around the words, leave them one place only. */
    private val placed: Boolean
        get() = when (ground) {
            CardGround.ETCHING, CardGround.FADE, CardGround.BOOK -> false
            CardGround.HALF -> true
            else -> look.decor != CardDecor.PAGE
        }
}
