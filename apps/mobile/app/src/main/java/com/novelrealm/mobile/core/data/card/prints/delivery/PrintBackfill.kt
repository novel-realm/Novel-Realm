package com.novelrealm.mobile.core.data.card.prints.delivery

import com.novelrealm.client.api.QuoteApi
import com.novelrealm.client.model.PageResponseQuoteResponse
import com.novelrealm.client.model.QuoteResponse
import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.data.card.prints.image.live
import com.novelrealm.mobile.core.data.card.prints.image.toCardDraft
import com.novelrealm.mobile.core.data.card.prints.image.toCardPrint
import com.novelrealm.mobile.core.data.card.recipe.PictureSource
import com.novelrealm.mobile.core.data.card.store.cards.CardDraft
import com.novelrealm.mobile.core.data.card.store.files.CardDisk
import com.novelrealm.mobile.core.data.card.store.files.CardKeys
import com.novelrealm.mobile.core.data.card.store.files.StoredCard
import com.novelrealm.mobile.core.data.card.store.files.record
import com.novelrealm.mobile.core.data.card.store.files.replace
import com.novelrealm.mobile.core.data.card.store.files.saveCard
import com.novelrealm.mobile.core.data.card.store.files.saveDraft
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.data.passage.QUOTES_PER_PAGE
import com.novelrealm.mobile.core.data.passage.QuoteFilter
import com.novelrealm.mobile.core.data.passage.isLastPage
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.dataOrNull
import com.novelrealm.mobile.core.network.isTransient
import com.novelrealm.mobile.core.network.safeApiCall
import com.novelrealm.mobile.core.ui.date.parseInstant
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable

private const val REST_MILLIS = 500L

@Serializable
private data class Scan(val page: Int = 0, val finished: Long = 0)

internal class PrintBackfill(
    private val disk: CardDisk,
    private val quotes: QuoteApi,
    private val print: suspend (CardPassage, CardDraft) -> ApiResult<CardPrint>,
    private val delivery: PrintDelivery,
) {
    private val cursor = File(disk.files.root, "scan.json")

    suspend fun run(): Boolean {
        val scan = disk.access { cursor.record<Scan>() ?: Scan() } ?: return false

        return System.currentTimeMillis() - scan.finished in 0..TimeUnit.DAYS.toMillis(1) || resume(scan.page)
    }

    private suspend fun resume(page: Int): Boolean {
        var next: Scan? = Scan(page)

        while (disk.active && next != null && next.finished == 0L) {
            val index = next.page
            val result = safeApiCall {
                quotes.list(sort = QuoteFilter.SORT_OLDEST, page = index, size = QUOTES_PER_PAGE)
            }

            if (result is ApiResult.Error) return !result.isTransient

            next = process(requireNotNull(result.dataOrNull()))
        }

        return next != null
    }

    private suspend fun process(batch: PageResponseQuoteResponse): Scan? {
        if (!batch.content.all { update(it) }) return null

        val next = if (batch.isLastPage) Scan(finished = System.currentTimeMillis()) else Scan(batch.page + 1)

        if (!batch.isLastPage) delay(REST_MILLIS)

        return disk.access { cursor.replace(next) }?.let { next }
    }

    suspend fun received(quotes: List<QuoteResponse>): Boolean {
        if (quotes.all { update(it) }) return true

        // A chapter fetched outside the scan may include a new design on an already completed page.
        disk.access { cursor.replace(Scan()) }

        return false
    }

    suspend fun update(quote: QuoteResponse): Boolean {
        if (!disk.active) return true

        val passage = CardPassage.from(quote)
        val keys = CardKeys.of(quote.id, passage)
        val local = disk.access { saved(keys.current) ?: saved(keys.passage) }
        val remote = quote.print?.toCardPrint()

        return when {
            remote != null -> {
                accept(keys, local, remote)
                true
            }

            local?.refused != null || local?.pending == true -> true
            else -> convert(quote, local, passage, keys)
        }
    }

    private suspend fun convert(quote: QuoteResponse, local: StoredCard?, passage: CardPassage,
        keys: CardKeys): Boolean {
        val draft = choose(local?.print, quote)?.takeUnless {
            it.recipe.picture.source == PictureSource.PHOTO && it.photo == null
        } ?: return true

        return when (val rendered = print(passage, draft)) {
            is ApiResult.Error -> !rendered.isTransient
            is ApiResult.Success -> !record(keys, local, rendered.data) || send(quote.id)
        }
    }

    private suspend fun send(id: Long): Boolean {
        disk.changed(id.toString())

        val sent = delivery.ensure(id, null)
        delay(REST_MILLIS)

        return sent !is ApiResult.Error || !sent.retryPrint
    }

    private suspend fun record(keys: CardKeys, local: StoredCard?, rendered: CardPrint) = disk.access {
        // A foreground save which finished during composition always wins.
        if ((saved(keys.current) ?: saved(keys.passage)) != local) return@access false

        saveCard(keys.current, StoredCard(rendered, keys.passage))
        true
    } == true

    private suspend fun choose(local: CardPrint?, quote: QuoteResponse): CardDraft? {
        val old = quote.card
        val saved = local?.draft

        return when {
            saved == null -> old?.toCardDraft()
            local.id == null -> saved.copy(photo = existing(saved.photo) ?: old?.photoUrl)
            old != null && compareValues(parseInstant(old.updatedAt), parseInstant(local.updatedAt)) > 0 ->
                old.toCardDraft()
            else -> null
        }
    }

    private suspend fun existing(key: String?) = key?.takeIf {
        disk.access { original(it) != null || photo(it).isFile } == true
    }

    private suspend fun accept(keys: CardKeys, local: StoredCard?, remote: CardPrint) {
        if (remote.recipe == null || local?.print.live(remote) !== remote) return

        disk.access {
            val before = saved(keys.current)

            if ((before ?: saved(keys.passage)) != local) return@access

            val previous = local?.print?.takeIf { it.id == null }?.draft

            if (previous != null && previous != remote.draft && pending(keys.current) == null) {
                saveDraft(keys.current, previous)
            }

            saveCard(keys.current, StoredCard(remote, keys.passage))
        }

        disk.changed(keys.current)
    }
}
