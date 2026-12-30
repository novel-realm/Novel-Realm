package com.novelrealm.mobile.core.data.card.shown

import android.graphics.Bitmap
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.request.Options
import coil3.request.allowHardware
import coil3.size.pxOrElse
import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.ui.card.picture.PlainCard
import java.io.IOException

/**
 * The image loader reads a quote without a card as any picture: drawn off the main thread at the size asked, and kept
 * in the memory cache of the loader.
 */
class PlainCardFetcher(private val card: PlainCard, private val options: Options,
    private val cards: () -> PlainCards) : Fetcher {

    override suspend fun fetch(): FetchResult {
        val width = options.size.width.pxOrElse { CardPrint.WIDTH }.coerceAtMost(CardPrint.WIDTH)
        val drawn = cards().draw(card, width) ?: throw IOException("The cover of ${card.face.novel} cannot be read")

        return ImageFetchResult(drawn.onTheScreen().asImage(), isSampled = width < CardPrint.WIDTH, DataSource.DISK)
    }

    /** In the memory of the screen already, so that no frame of a list waits for it. */
    private fun Bitmap.onTheScreen(): Bitmap {
        if (!options.allowHardware) return this

        return copy(Bitmap.Config.HARDWARE, false)?.also { recycle() } ?: this
    }

    class Factory(private val cards: () -> PlainCards) : Fetcher.Factory<PlainCard> {
        override fun create(data: PlainCard, options: Options, imageLoader: ImageLoader): Fetcher =
            PlainCardFetcher(data, options, cards)
    }
}
