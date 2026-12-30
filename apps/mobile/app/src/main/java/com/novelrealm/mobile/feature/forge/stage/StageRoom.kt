package com.novelrealm.mobile.feature.forge.stage

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.novelrealm.mobile.core.carddraw.press.CardBox
import com.novelrealm.mobile.core.carddraw.press.CardPress
import com.novelrealm.mobile.core.data.card.recipe.CardMoves
import com.novelrealm.mobile.core.data.card.recipe.CardRatio
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.ui.card.alone.AloneRoom
import com.novelrealm.mobile.feature.forge.press.PressedCard
import com.novelrealm.mobile.feature.forge.view.CardPiece
import com.novelrealm.mobile.feature.forge.view.ForgeView

/** The room of the card on the screen, in pixels: above the [tools], and [alone]. */
@Immutable
internal data class StageRoom(val tools: Rect, val alone: AloneRoom) {
    /** The card as large as its room allows, in the middle of it. */
    fun card(ratio: CardRatio, byItself: Boolean): Rect {
        val tall = ratio.height / CardPress.WIDTH

        if (byItself) return alone.place(1 / tall)

        val width = minOf(tools.width, tools.height / tall).coerceAtLeast(0f)
        val size = Size(width, width * tall)

        return Rect(tools.center - Offset(size.width / 2, size.height / 2), size)
    }
}

/** A point of the screen on the card this rectangle shows, in units of a card 1080 wide. */
internal fun Rect.unitsOf(point: Offset): Offset = (point - topLeft) / unit

/** A unit of the card, in pixels. */
internal val Rect.unit: Float get() = width / CardPress.WIDTH

/** A box of the card on the screen. */
internal fun Rect.onScreen(box: CardBox): Rect =
    Rect(left + box.left * unit, top + box.top * unit, left + box.right * unit, top + box.bottom * unit)

@Immutable
internal data class StageScene(val card: PressedCard, val frame: Rect, val view: ForgeView)

/** A piece of the card on its way: [moves] is where it has come, [base] the card it left. */
@Immutable
internal data class StageDrag(
    val piece: CardPiece,
    val moves: CardMoves,
    val base: CardRecipe,
    val moving: Boolean = false,
    val released: Boolean = false,
) {
    /** How far the piece stands from where the card draws it, in units of the card. */
    val shift: Offset
        get() = when (piece) {
            CardPiece.TEXT -> Offset((moves.textX - base.moved.textX).toFloat(),
                (moves.textY - base.moved.textY).toFloat())
            else -> Offset((moves.creditX - base.moved.creditX).toFloat(),
                (moves.creditY - base.moved.creditY).toFloat())
        }

    val centred: Boolean get() = (if (piece == CardPiece.TEXT) moves.textX else moves.creditX) == 0

    val guided: Boolean get() = moving && !released && centred && piece == CardPiece.TEXT

    // An unchanged edit has no new frame to signal that the drag ended.
    fun landed(card: PressedCard): Boolean = released && (card.recipe != base || moves == base.moved)
}
