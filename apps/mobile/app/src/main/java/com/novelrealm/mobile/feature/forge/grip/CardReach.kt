package com.novelrealm.mobile.feature.forge.grip

import androidx.compose.ui.geometry.Offset
import com.novelrealm.mobile.core.carddraw.press.CardBox
import com.novelrealm.mobile.core.carddraw.press.CardPictures
import com.novelrealm.mobile.core.carddraw.press.CardSheet
import com.novelrealm.mobile.core.data.card.recipe.CardPicture
import com.novelrealm.mobile.core.data.card.recipe.CardRange
import com.novelrealm.mobile.feature.forge.press.PressedCard
import com.novelrealm.mobile.feature.forge.view.CardPiece
import com.novelrealm.mobile.feature.forge.view.ForgeTab
import com.novelrealm.mobile.feature.forge.view.ForgeView

private const val AROUND_TEXT = 17f
private const val AROUND_SIGNATURE = 12f

/** What a finger at [point] takes, by the tool that is open and what lies there. */
internal fun PressedCard.grip(point: Offset, view: ForgeView): CardGrip {
    val word = if (view.byWord) sheet.wordAt(point) else null

    if (word != null) return CardGrip.Words(word)

    val piece = sheet.pieceAt(point).takeUnless { aims(view) }

    return when {
        piece != null -> CardGrip.Move(piece, point, recipe.moved)
        recipe.look.ground.pictured -> CardGrip.Aim(point, recipe.picture.placed(pictures))
        else -> CardGrip.Touch
    }
}

internal fun PressedCard.pinch(spread: Float, view: ForgeView): CardGrip =
    CardGrip.Pinch(spread, recipe.look.size, recipe.picture.takeIf { aims(view) })

/** The background tab lets a drag start on the words and still move the picture. */
private fun PressedCard.aims(view: ForgeView): Boolean =
    view.tab == ForgeTab.GROUND && recipe.look.ground.pictured

internal fun CardPicture.placed(pictures: CardPictures) = copy(
    panX = panX ?: pictures.panX,
    panY = panY ?: pictures.panY,
)

/** The place in the sentence of the word under [point]. */
internal fun CardSheet.wordAt(point: Offset): Int? =
    if (initialBox?.contains(point) == true) 0 else words.indexOfFirst { point in it.box }.takeIf { it >= 0 }

/** The text from one word to another, both included. */
internal fun CardSheet.rangeOf(words: IntRange): CardRange? {
    val first = this.words.getOrNull(words.first)
    val last = this.words.getOrNull(words.last)

    return if (first == null || last == null) null else CardRange(first.range.start, last.range.end)
}

private fun CardSheet.pieceAt(point: Offset): CardPiece? = when {
    signatureBox?.near(point, AROUND_SIGNATURE) == true -> CardPiece.SIGNATURE
    textBox.near(point, AROUND_TEXT) -> CardPiece.TEXT
    else -> null
}

private fun CardBox.near(point: Offset, by: Float): Boolean =
    CardBox(left - by, top - by, right + by, bottom + by).contains(point)

private operator fun CardBox.contains(point: Offset): Boolean =
    point.x in left..right && point.y in top..bottom
