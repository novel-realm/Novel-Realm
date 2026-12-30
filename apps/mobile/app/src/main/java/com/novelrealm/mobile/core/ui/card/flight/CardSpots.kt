package com.novelrealm.mobile.core.ui.card.flight

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect

/**
 * The cards the screens of the app show, so that one opened in full comes from the place it was touched at. One for the
 * whole app: a drawer is a window of its own, which fades over the card touched in it.
 */
@Stable
internal object CardSpots {
    private val spots = mutableStateListOf<CardSpot>()
    private var touched: CardSpot? = null

    /** The card that left its place for the screen that shows it alone, and leaves it empty meanwhile. */
    var away by mutableStateOf<CardSpot?>(null)

    fun add(spot: CardSpot) = spots.add(spot)

    fun remove(spot: CardSpot) {
        spots.remove(spot)

        if (touched === spot) touched = null
    }

    fun touched(spot: CardSpot) {
        touched = spot
    }

    /** The card of these [words] that a finger just touched, else the first one on the screen. */
    fun leaving(words: String): CardSpot? {
        val spot = touched?.takeIf { it.words == words } ?: nearest(words, null)

        touched = null

        return spot
    }

    /** Where a card of these [words] goes back: to the [origin] it left, or the closest to it on a new screen. */
    fun returning(words: String, origin: CardOrigin?): CardSpot? =
        origin?.spot?.takeIf { it in spots && it.words == words && it.drawer == null }
            ?: nearest(words, origin?.place)

    private fun nearest(words: String, place: Rect?): CardSpot? =
        spots.filter { it.words == words && it.onScreen && it.drawer == null }.minByOrNull { spot ->
            val centre = spot.rect()?.center

            if (place == null || centre == null) 0f else (centre - place.center).getDistanceSquared()
        }
}

/** The card a screen alone comes from, and the [place] it had then. */
internal class CardOrigin(val spot: CardSpot, val place: Rect?) {
    val words = spot.words
}
