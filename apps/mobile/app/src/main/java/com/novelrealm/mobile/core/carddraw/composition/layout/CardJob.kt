package com.novelrealm.mobile.core.carddraw.composition.layout

import com.novelrealm.mobile.core.carddraw.press.CardMode
import com.novelrealm.mobile.core.carddraw.press.CardPictures
import com.novelrealm.mobile.core.carddraw.press.CardSubject
import com.novelrealm.mobile.core.data.card.dressing.source
import com.novelrealm.mobile.core.data.card.recipe.CardDecor
import com.novelrealm.mobile.core.data.card.recipe.CardLook
import com.novelrealm.mobile.core.data.card.recipe.CardMoves
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardSignature
import java.util.Locale

internal class CardJob(
    val recipe: CardRecipe,
    val subject: CardSubject,
    val pictures: CardPictures,
    val mode: CardMode,
) {
    val body = recipe.words.source(subject.words)
    val tile = mode == CardMode.TILE
    val blank = mode == CardMode.GROUND || body.isBlank()
    val locale: Locale = Locale.forLanguageTag(subject.language)
    val look: CardLook = recipe.look
    val height = recipe.ratio.height.toFloat()
    val hasNote = !tile && !blank && recipe.credits.note.isNotBlank()
    val dragged = recipe.moved != CardMoves()
    val page = look.decor == CardDecor.PAGE && !blank
    val strips = look.decor == CardDecor.STRIPS
    val signature = when {
        tile || blank -> CardSignature.NONE
        page && look.signature == CardSignature.UNDER -> CardSignature.LEFT
        else -> look.signature
    }

    val title = if (recipe.words.rewrite == null) subject.title else subject.adapted
}
