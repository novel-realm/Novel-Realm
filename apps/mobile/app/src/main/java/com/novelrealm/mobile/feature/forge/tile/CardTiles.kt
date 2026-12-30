package com.novelrealm.mobile.feature.forge.tile

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.ui.graphics.ImageBitmap
import com.novelrealm.mobile.core.carddraw.press.CardMode
import com.novelrealm.mobile.core.carddraw.press.CardPart
import com.novelrealm.mobile.core.carddraw.stroke.PenTiles
import com.novelrealm.mobile.core.data.card.recipe.CardPen
import com.novelrealm.mobile.core.data.card.store.cards.CardDraft
import com.novelrealm.mobile.feature.forge.press.LiftedCard
import com.novelrealm.mobile.feature.forge.press.PressedCard

/**
 * The card a tile shows, as [draft] makes it. A [closer] look shows only its corner, so that a fine matter can be told
 * from another.
 */
@Immutable
internal data class TileCard(val draft: CardDraft, val mode: CardMode = CardMode.TILE, val closer: Float = 1f)

/** The picture of a tile, [width] pixels wide. */
@Immutable
internal data class TileRequest(val card: TileCard, val width: Int)

/** The tile of a [pen], null being the eraser, in the colours the card gives its marks. */
@Immutable
internal data class PenRequest(val pen: CardPen?, val marker: Int, val line: Int)

/** Where the tools take their small pictures of the card, drawn off the main thread. */
@Stable
internal interface CardTiles {
    /** The picture already drawn, for a tile that comes back on the screen. */
    fun ready(request: TileRequest): ImageBitmap?

    suspend fun tile(request: TileRequest): ImageBitmap?

    suspend fun pen(request: PenRequest, pens: PenTiles): ImageBitmap

    /** The [part] of the card that a finger moves, apart from the rest. */
    suspend fun lift(card: PressedCard, part: CardPart): LiftedCard
}
