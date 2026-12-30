package com.novelrealm.mobile.feature.forge.tile

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.novelrealm.mobile.core.carddraw.press.CardPart
import com.novelrealm.mobile.core.carddraw.stroke.PenTiles
import com.novelrealm.mobile.feature.forge.press.LiftedCard
import com.novelrealm.mobile.feature.forge.press.PressedCard
import com.novelrealm.mobile.feature.forge.press.StagePress
import com.novelrealm.mobile.feature.forge.press.lift
import kotlin.math.roundToInt
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

private const val CACHE = 16 * 1024 * 1024
private const val HANDS = 2

/** Draws each tile once, a couple at a time so that the card on the stage never waits for them. */
internal class TilePress(private val press: StagePress) : CardTiles {
    private val cache = object : LruCache<TileRequest, ImageBitmap>(CACHE) {
        override fun sizeOf(key: TileRequest, value: ImageBitmap): Int = value.asAndroidBitmap().allocationByteCount
    }

    private val hands = Semaphore(HANDS)

    override fun ready(request: TileRequest): ImageBitmap? = cache[request]

    override suspend fun tile(request: TileRequest): ImageBitmap? = ready(request) ?: hands.withPermit {
        ready(request) ?: drawn(request)?.also { cache.put(request, it) }
    }

    override suspend fun pen(request: PenRequest, pens: PenTiles): ImageBitmap =
        press.prepare { pens.penTile(request.pen, request.marker, request.line).asImageBitmap() }

    override suspend fun lift(card: PressedCard, part: CardPart): LiftedCard = press.prepare { card.lift(part) }

    private suspend fun drawn(request: TileRequest): ImageBitmap? {
        val (draft, mode, closer) = request.card
        val whole = press.press(draft, mode, (request.width * closer).roundToInt())?.image

        return if (closer == 1f) whole else whole?.corner(request.width)
    }
}

/** The first corner of the picture, [width] pixels wide and of the same shape. */
private fun ImageBitmap.corner(width: Int): ImageBitmap =
    Bitmap.createBitmap(asAndroidBitmap(), 0, 0, width, height * width / this.width).asImageBitmap()
