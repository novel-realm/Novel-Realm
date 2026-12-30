package com.novelrealm.mobile.core.ui.card.flight

import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.animateFloat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.util.lerp
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance

private const val ARRIVAL_SCALE = 0.96f

/** The place a card left shows it again just before it lands, so that no frame finds it empty. */
private const val TAKE_OFF = 0.01f

/** The part of the way after which the words around the card start to show. */
private const val BARS_FROM = 0.4f

/**
 * The way of a card between the place it was touched at and the middle of the screen that shows it alone: [shown] goes
 * from 0 to 1 as it comes and back as it leaves, and [from] is that place, null when no card stands there.
 */
@Stable
class CardFlight internal constructor(private val progress: State<Float>, internal val grows: Boolean,
    internal val from: () -> Rect?) {
    val shown: Float get() = progress.value

    /** How much of the words around the card shows: they follow it once it is on its way. */
    val bars: Float get() = ((shown - BARS_FROM) / (1f - BARS_FROM)).coerceIn(0f, 1f)

    companion object {
        /** A card already in its place. */
        val Arrived = CardFlight(mutableFloatStateOf(1f), grows = false) { null }
    }
}

/** Draws the card at every point of the way of its [flight], from its own place in the layout. */
fun Modifier.flying(flight: CardFlight): Modifier = layout { measurable, constraints ->
    val card = measurable.measure(constraints)

    layout(card.width, card.height) {
        val place = coordinates?.takeIf { it.isAttached }?.positionOnScreen()

        card.placeWithLayer(0, 0) {
            val start = if (place == null || flight.shown == 1f) null else flight.from()

            if (start == null || place == null) arriving(flight)
            else leaving(start.translate(-place), flight.shown)
        }
    }
}

/** Keeps the neighbours of the card in [flight] out of sight until it arrived. */
fun Modifier.waiting(flight: CardFlight): Modifier = graphicsLayer { alpha = if (flight.shown == 1f) 1f else 0f }

/** A card that comes from nowhere on the screen fades in, and grows to its size with full motion. */
private fun GraphicsLayerScope.arriving(flight: CardFlight) {
    alpha = flight.shown
    scaleX = if (flight.grows) lerp(ARRIVAL_SCALE, 1f, flight.shown) else 1f
    scaleY = scaleX
}

private fun GraphicsLayerScope.leaving(start: Rect, shown: Float) {
    transformOrigin = TransformOrigin(0f, 0f)
    scaleX = lerp(start.width / size.width, 1f, shown)
    scaleY = scaleX
    translationX = lerp(start.left, 0f, shown)
    translationY = lerp(start.top, 0f, shown)
}

/**
 * The flight of the card of these [words] with the transition of its screen. It stays in its place while another
 * screen comes over it or leaves it, which [covered] tells. Without full motion, or out of a drawer, it only fades.
 */
@Composable
fun rememberCardFlight(words: String, covered: () -> Boolean): CardFlight {
    val motion = materialAppearance().motion
    val origin = remember { CardSpots.leaving(words)?.let { CardOrigin(it, it.rect()) } }
    val drawer = remember { origin?.spot?.drawer }
    val shown = shownWithItsScreen(motion, inPlace = drawer != null, covered)

    if (drawer != null) DrawerFade(drawer, motion)

    if (drawer != null || motion != NrMotion.Full) {
        return remember(shown) { CardFlight(shown, grows = false) { null } }
    }

    val spot = returningSpot(words, origin) { shown.value }

    return remember(shown, spot, words) {
        CardFlight(shown, grows = true) { spot?.rect() ?: origin?.place?.takeIf { origin.words == words } }
    }
}

@Composable
private fun shownWithItsScreen(motion: NrMotion, inPlace: Boolean, covered: () -> Boolean): State<Float> {
    val transition = LocalNavAnimatedContentScope.current.transition
    var arrived by rememberSaveable { mutableStateOf(inPlace) }

    // A screen that already arrived, or that another one covers, keeps its card in its place.
    val still = { state: EnterExitState -> if (state == EnterExitState.PreEnter) arrived else covered() }

    SideEffect(transition.currentState) { if (transition.currentState == EnterExitState.Visible) arrived = true }

    return transition.animateFloat({
        if (targetState == EnterExitState.PostExit) motion.cardDeparture() else motion.cardArrival()
    }, label = "card") { state -> if (state == EnterExitState.Visible || still(state)) 1f else 0f }
}

/** The place the card flies from or back to, which stays empty meanwhile. */
@Composable
private fun returningSpot(words: String, origin: CardOrigin?, shown: () -> Float): CardSpot? {
    val moving by remember { derivedStateOf { shown() < 1f } }
    val aloft by remember { derivedStateOf { shown() > TAKE_OFF } }
    val spot by remember(words, origin) {
        derivedStateOf { if (moving) CardSpots.returning(words, origin) else null }
    }

    DisposableEffect(spot, aloft) {
        CardSpots.away = spot.takeIf { aloft }
        onDispose { CardSpots.away = null }
    }

    return spot
}
