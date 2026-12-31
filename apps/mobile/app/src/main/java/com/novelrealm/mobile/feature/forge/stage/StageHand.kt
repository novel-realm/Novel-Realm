package com.novelrealm.mobile.feature.forge.stage

import android.os.SystemClock
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import com.novelrealm.mobile.core.data.card.dressing.withinPrint
import com.novelrealm.mobile.core.data.card.recipe.CardMoves
import com.novelrealm.mobile.feature.forge.edit.SceneEdit
import com.novelrealm.mobile.feature.forge.edit.WordEdit
import com.novelrealm.mobile.feature.forge.editor.ForgeAction
import com.novelrealm.mobile.feature.forge.grip.CardGrip
import com.novelrealm.mobile.feature.forge.grip.pinch
import com.novelrealm.mobile.feature.forge.grip.rangeOf
import com.novelrealm.mobile.feature.forge.grip.wordAt
import com.novelrealm.mobile.feature.forge.press.PressedCard
import com.novelrealm.mobile.feature.forge.view.CardPiece
import com.novelrealm.mobile.feature.forge.view.ForgeView

private const val BESIDE_GUARD_MS = 400L

/** The gestures of the stage, turned into actions. [drag] is read while drawing, so that a move composes nothing. */
@Stable
internal class StageHand(
    private val scene: () -> StageScene?,
    private val act: (ForgeAction) -> Unit,
    private val feel: StageFeel,
) {
    var drag by mutableStateOf<StageDrag?>(null)
        private set

    val held: CardPiece? by derivedStateOf { drag?.piece }

    private var grip: CardGrip? = null
    private var moved = false
    private var cutting = false
    private var besideAfter = 0L

    fun press(point: Offset) {
        val now = scene()
        moved = false
        grip = now?.gripAt(point, feel)
        cutting = now?.view?.shortening == true

        when (val taken = grip) {
            is CardGrip.Words -> show(taken)
            is CardGrip.Move -> now?.card?.recipe?.let { drag = StageDrag(taken.piece, it.moved, it) }
            else -> Unit
        }
    }

    fun hold() {
        val now = scene()?.takeUnless { it.view.alone || moved } ?: return
        val words = grip?.from?.let(now.card.sheet::wordAt)?.let { CardGrip.Words(it) } ?: return

        drag = null
        grip = words
        cutting = false
        feel.held()
        act(ForgeAction.Show(now.view.marking()))
        show(words)
    }

    fun slide(point: Offset) {
        val now = scene() ?: return
        val at = now.frame.unitsOf(point)

        when (val taken = grip) {
            is CardGrip.Words -> now.card.sheet.wordAt(at)?.takeIf { it != taken.last }?.let { word ->
                taken.copy(last = word).also { grip = it }.let(::show)
            }
            is CardGrip.Move -> move(now, taken.at(at))
            is CardGrip.Aim -> {
                if (!moved) act(ForgeAction.Show(now.view.copy(held = CardPiece.PICTURE)))

                act(ForgeAction.Preview(taken.at(at)))
            }
            is CardGrip.Handle -> act(ForgeAction.Preview(taken.at(at)))
            else -> Unit
        }

        moved = true
    }

    fun pinch(spread: Float) {
        val now = scene()?.takeUnless { it.view.alone }
        val taken = grip

        when {
            taken is CardGrip.Pinch -> act(ForgeAction.Preview(taken.at(spread)))
            now == null -> grip = null
            else -> {
                drop()

                if (spread > 0f) grip = now.card.pinch(spread, now.view)
            }
        }

        moved = true
    }

    fun lift(at: Long = SystemClock.uptimeMillis()) {
        val now = scene()
        val taken = grip
        grip = null

        when {
            now == null -> drop()
            now.view.alone -> {
                if (taken == CardGrip.Touch || !moved && at > besideAfter) act(ForgeAction.Show(now.view.toggleTools()))
            }
            taken.touches(moved, cutting) -> alone(now.view, at)
            taken is CardGrip.Move -> release()
            taken is CardGrip.Words || taken != null && moved -> act(ForgeAction.Settle)
        }
    }

    fun drop() {
        if (grip != null && grip !is CardGrip.Move) act(ForgeAction.Preview(null))

        grip = null
        drag = null
    }

    fun drawn(card: PressedCard) {
        if (drag?.landed(card) == true) drag = null
    }

    private fun move(now: StageScene, moves: CardMoves) {
        val before = drag ?: return
        val next = before.copy(moves = moves, moving = true)

        if (!moved) act(ForgeAction.Show(now.view.copy(held = before.piece)))

        if (next.centred && !before.centred) feel.centred()

        drag = next
    }

    private fun release() {
        val held = drag ?: return
        val dropped = held.copy(moves = held.moves.withinPrint(), released = true)

        drag = dropped
        act(ForgeAction.Edit(SceneEdit.Move(dropped.moves)))
        scene()?.card?.let(::drawn)
    }

    private fun show(words: CardGrip.Words) {
        val now = scene() ?: return
        val range = now.card.sheet.rangeOf(words.range) ?: return

        act(ForgeAction.Preview(if (cutting) WordEdit.Keep(range) else WordEdit.Mark(range, now.view.pen)))
    }

    private fun alone(view: ForgeView, at: Long) {
        besideAfter = at + BESIDE_GUARD_MS
        drop()
        act(ForgeAction.Preview(null))
        act(ForgeAction.Show(view.toggleTools()))
    }
}
