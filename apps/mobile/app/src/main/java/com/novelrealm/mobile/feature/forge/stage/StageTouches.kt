package com.novelrealm.mobile.feature.forge.stage

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Density
import com.novelrealm.mobile.core.designsystem.bounding.NrBounding
import com.novelrealm.mobile.core.designsystem.editor.NrEditorGeometry
import com.novelrealm.mobile.core.designsystem.haptics.NrHaptics
import com.novelrealm.mobile.feature.forge.grip.CardGrip
import com.novelrealm.mobile.feature.forge.grip.grip
import com.novelrealm.mobile.feature.forge.view.CardPiece

private const val HOLD = 380L

/** One finger drags, presses long or touches; two size. The finger left after a pinch does nothing. */
internal fun Modifier.stageTouches(hand: StageHand): Modifier = pointerInput(hand) {
    awaitEachGesture {
        val first = awaitFirstDown()

        first.consume()
        hand.press(first.position)

        if (settles(hand, first)) hand.lift() else hand.drop()
    }
}

/** Follows the fingers until the last one leaves; false when the system took the gesture away. */
private suspend fun AwaitPointerEventScope.settles(hand: StageHand, first: PointerInputChange): Boolean {
    val slop = NrEditorGeometry.dragSlop.toPx()
    var holding = true
    var sliding = false
    var pinching = false

    while (true) {
        val event = next(first, holding && !sliding && !pinching)

        if (event == null) {
            holding = false
            hand.hold()
            continue
        }

        val down = event.changes.filter { it.pressed }

        if (down.isEmpty()) return event.changes.none { it.isConsumed }

        val at = down.first().position
        pinching = pinching || down.size > 1
        sliding = sliding || (at - first.position).getDistance() >= slop

        if (down.size > 1) hand.pinch((at - down[1].position).getDistance())
        else if (sliding && !pinching) hand.slide(at)

        event.changes.forEach { it.consume() }
    }
}

/** The next event, or null once the finger has stayed long enough. */
private suspend fun AwaitPointerEventScope.next(first: PointerInputChange, waiting: Boolean): PointerEvent? {
    if (!waiting) return awaitPointerEvent()

    val left = first.uptimeMillis + HOLD - currentEvent.changes.maxOf { it.uptimeMillis }

    return if (left <= 0) null else withTimeoutOrNull(left) { awaitPointerEvent() }
}

internal fun CardGrip?.touches(moved: Boolean, cutting: Boolean): Boolean = when (this) {
    null, is CardGrip.Handle -> false
    is CardGrip.Words -> cutting && first == last
    else -> !moved
}

internal fun StageScene.gripAt(point: Offset, feel: StageFeel): CardGrip? {
    if (view.alone) return CardGrip.Touch.takeIf { point in frame }

    val at = frame.unitsOf(point)
    val box = card.sheet.textBox

    return when {
        view.held == CardPiece.TEXT && feel.onHandle(frame.onScreen(box), point) ->
            CardGrip.Handle(Offset(box.left, box.top), at, card.recipe.look.size)
        point !in frame -> null
        else -> card.grip(at, view)
    }
}

internal interface StageFeel {
    fun held()

    fun centred()

    fun onHandle(box: Rect, point: Offset): Boolean
}

@Stable
internal class PhoneFeel(private val haptics: NrHaptics, private val density: Density) : StageFeel {
    override fun held() = haptics.longPress()

    override fun centred() = haptics.tick()

    override fun onHandle(box: Rect, point: Offset): Boolean =
        NrBounding(box, sizable = true).holdsHandle(point, density)
}
