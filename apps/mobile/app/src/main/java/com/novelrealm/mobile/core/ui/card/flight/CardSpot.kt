package com.novelrealm.mobile.core.ui.card.flight

import android.view.Window
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.window.DialogWindowProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner

internal fun Modifier.cardSpot(words: String): Modifier = this then CardSpotElement(words)

private data class CardSpotElement(val words: String) : ModifierNodeElement<CardSpot>() {
    override fun create() = CardSpot(words)

    override fun update(node: CardSpot) {
        node.words = words
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "cardSpot"
    }
}

internal class CardSpot(var words: String) : Modifier.Node(), PointerInputModifierNode, DrawModifierNode,
    CompositionLocalConsumerModifierNode {
    override fun onAttach() {
        CardSpots.add(this)
    }

    override fun onDetach() = CardSpots.remove(this)

    override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) {
        if (pass == PointerEventPass.Initial && pointerEvent.changes.any { it.changedToDownIgnoreConsumed() }) {
            CardSpots.touched(this)
        }
    }

    override fun onCancelPointerInput() = Unit

    override fun ContentDrawScope.draw() {
        if (CardSpots.away !== this@CardSpot) drawContent()
    }

    /** Whether the screen of this card is the one shown, or on its way: a screen covered by others keeps its cards. */
    val onScreen: Boolean get() = isAttached && rect() != null &&
        currentValueOf(LocalLifecycleOwner).lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)

    /** The window of the drawer this card is in, null for one on a screen of the app. */
    val drawer: Window? get() = if (isAttached) (currentValueOf(LocalView).parent as? DialogWindowProvider)?.window
        else null

    /** The card on the screen of the phone, whole; null while no part of it shows. */
    fun rect(): Rect? {
        val place = if (isAttached) requireLayoutCoordinates() else return null

        return if (!place.isAttached || place.boundsInWindow().isEmpty) null
        else Rect(place.positionOnScreen(), place.size.toSize())
    }
}
