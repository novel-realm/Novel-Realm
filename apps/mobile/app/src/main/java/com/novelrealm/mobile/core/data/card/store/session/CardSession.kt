package com.novelrealm.mobile.core.data.card.store.session

import com.novelrealm.client.api.QuoteApi
import com.novelrealm.client.model.QuoteResponse
import com.novelrealm.mobile.core.data.card.prints.delivery.FirstPrint
import com.novelrealm.mobile.core.data.card.prints.delivery.PrintBackfill
import com.novelrealm.mobile.core.data.card.prints.delivery.PrintDelivery
import com.novelrealm.mobile.core.data.card.prints.delivery.PrintServer
import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.data.card.prints.image.CardPrints
import com.novelrealm.mobile.core.data.card.prints.media.CardPhotos
import com.novelrealm.mobile.core.data.card.prints.media.CardRenderer
import com.novelrealm.mobile.core.data.card.prints.styles.CardStyles
import com.novelrealm.mobile.core.data.card.prints.styles.StyleDelivery
import com.novelrealm.mobile.core.data.card.prints.work.CardWorker
import com.novelrealm.mobile.core.data.card.store.cards.AccountCards
import com.novelrealm.mobile.core.data.card.store.files.CardDisk
import kotlinx.coroutines.launch
import retrofit2.Retrofit
import retrofit2.create

internal class CardSession(
    private val device: CardDevice,
    val disk: CardDisk,
    server: Retrofit,
    reader: () -> String?,
) {
    private val photos = CardPhotos(disk, device.media)
    private val renderer = CardRenderer(disk, device.media, photos, reader)
    private val quotes = server.create<QuoteApi>()
    private val upload = FirstPrint(quotes, renderer::print, PrintServer(disk, server.create(), photos::jpeg))
    private val styleDelivery = StyleDelivery(disk, server.create())
    val problems = CardProblems(disk)
    private val delivery = PrintDelivery(disk, upload, problems::report)

    val prints = CardPrints(disk, device.media, photos, renderer, delivery)
    private val backfill = PrintBackfill(disk, quotes, renderer::print, delivery)
    val store = AccountCards(disk, prints::print) { id -> send { delivery.ensure(id, null) } }
    val styles = CardStyles(disk, device::name) { send { styleDelivery.sync() } }

    suspend fun attach(quoteId: Long, print: CardPrint) =
        if (print.id == null) prints.ensure(quoteId, print) else delivery.renew(quoteId, print)

    fun received(quotes: List<QuoteResponse>) {
        val illustrated = quotes.filter { it.card != null || it.print != null }

        if (illustrated.isEmpty()) return

        device.scope.launch {
            if (!backfill.received(illustrated)) CardWorker.enqueue(device.context, disk.owner)
        }
    }

    fun removed(id: Long) {
        device.scope.launch { delivery.removed(id) }
    }

    suspend fun sync(): Boolean {
        val printsSent = delivery.flush()
        val stylesSent = styleDelivery.sync()

        return printsSent && stylesSent && backfill.run()
    }

    private fun send(action: suspend () -> Unit) {
        if (!disk.active) return

        CardWorker.enqueue(device.context, disk.owner)
        device.scope.launch { action() }
    }
}
