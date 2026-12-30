package com.novelrealm.mobile.feature.forge.grip

import androidx.compose.ui.geometry.Offset
import com.novelrealm.mobile.core.data.card.recipe.CardMoves
import com.novelrealm.mobile.core.data.card.recipe.CardPicture
import com.novelrealm.mobile.feature.forge.edit.CardEdit
import com.novelrealm.mobile.feature.forge.edit.CardLevel
import com.novelrealm.mobile.feature.forge.edit.LookEdit
import com.novelrealm.mobile.feature.forge.edit.SceneEdit
import com.novelrealm.mobile.feature.forge.view.CardPiece
import kotlin.math.abs
import kotlin.math.roundToInt

private const val CENTRE = 14f
private const val PAN = 6.9f
private const val WHOLE = 100
private const val MAX_ZOOM = 80

/** What a finger holds of the card. Every measure is in units of a card 1080 wide. */
internal sealed interface CardGrip {
    /** Where the finger landed on a card that it may still move. */
    val from: Offset? get() = null

    /** The words from the one first touched to the one under the finger, by their place in the sentence. */
    data class Words(val first: Int, val last: Int = first) : CardGrip {
        val range: IntRange get() = minOf(first, last)..maxOf(first, last)
    }

    /** The words or the signature, moved from [start]. One brought near the middle of the card stands on it. */
    data class Move(val piece: CardPiece, override val from: Offset, val start: CardMoves) : CardGrip {
        fun at(point: Offset): CardMoves {
            val by = point - from

            return if (piece == CardPiece.TEXT) {
                start.copy(textX = centred(start.textX + by.x), textY = (start.textY + by.y).roundToInt())
            } else {
                start.copy(creditX = centred(start.creditX + by.x), creditY = (start.creditY + by.y).roundToInt())
            }
        }
    }

    /** The picture in its frame, which follows the finger; [start] has the place it holds, chosen or not. */
    data class Aim(override val from: Offset, val start: CardPicture) : CardGrip {
        fun at(point: Offset): CardEdit {
            val by = (point - from) / PAN

            return SceneEdit.Aim(pan(start.panX, by.x), pan(start.panY, by.y), start.zoom)
        }

        private fun pan(start: Int?, by: Float): Int = ((start ?: (WHOLE / 2)) - by).roundToInt().coerceIn(0, WHOLE)
    }

    /** The handle of the words, which sizes them by its distance to their first corner. */
    data class Handle(val corner: Offset, val start: Offset, val size: Float) : CardGrip {
        fun at(point: Offset): CardEdit =
            LookEdit.Level(CardLevel.SIZE, size * (point - corner).getDistance() / (start - corner).getDistance())
    }

    /** Two fingers [spread] apart: they size the words, or the [picture] when there is one to zoom. */
    data class Pinch(val spread: Float, val size: Float, val picture: CardPicture?) : CardGrip {
        fun at(spread: Float): CardEdit {
            val growth = spread / this.spread

            if (picture == null) return LookEdit.Level(CardLevel.SIZE, size * growth)

            return picture.zoomedBy(growth)
        }
    }

    /** A finger that only touches. */
    data object Touch : CardGrip
}

internal fun CardPicture.zoomedBy(growth: Float): SceneEdit.Aim {
    val next = ((WHOLE + zoom) * growth - WHOLE).roundToInt().coerceIn(0, MAX_ZOOM)

    return SceneEdit.Aim(panX, panY, next)
}

private fun centred(value: Float): Int = if (abs(value) < CENTRE) 0 else value.roundToInt()
