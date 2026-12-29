package com.novelrealm.mobile.feature.quote.drafting

import com.novelrealm.mobile.core.data.carddesign.CardDesignRepository
import com.novelrealm.mobile.core.data.quotecard.CardMediaRepository
import com.novelrealm.mobile.core.data.quotecard.QuoteCard
import com.novelrealm.mobile.core.data.quotecard.QuoteCardStore
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

private const val QUIET_MILLIS = 400L
private const val SERVER_WAIT_MILLIS = 5_000L
private const val QUOTE_PREFIX = "quote/"

/**
 * Keeps the changes as a draft on this device a moment after the last change, and saves the card when asked, under
 * [key]. A save also remembers the look and the ratio the next new card starts from, so a draft changes nothing the
 * profile shows, and gives the card of a quote to the server, so that every member prints it as saved.
 */
internal class CardAutosave(
    private val scope: CoroutineScope,
    private val media: CardMediaRepository,
    private val store: QuoteCardStore,
    private val key: String,
    private val server: CardDesignRepository,
) {
    private val writes = Mutex()
    private var pending: QuoteCard? = null
    private var timer: Job? = null

    fun changed(card: QuoteCard) {
        pending = card
        timer?.cancel()
        timer = scope.launch {
            delay(QUIET_MILLIS)
            flush()
        }
    }

    suspend fun flush() {
        writes.withLock {
            val card = pending ?: return

            pending = null

            val written = write { store.draft(key, card) }

            if (!written && pending == null) pending = card
        }
    }

    /**
     * Saves [card] for good, the draft dropped; false when the device could not write it. The server's copy follows in
     * the background, or within a few seconds at most when [awaitServer], whose failure the next start makes good.
     */
    suspend fun save(card: QuoteCard, awaitServer: Boolean = false): Boolean {
        timer?.cancel()

        val saved = writes.withLock {
            if (pending == card) pending = null

            write {
                store.write(key, card)
                store.remember(card.look, card.ratio)
            }
        }

        pending?.let(::changed)

        val quoteId = key.takeIf { saved && it.startsWith(QUOTE_PREFIX) }?.removePrefix(QUOTE_PREFIX)?.toLongOrNull()

        if (quoteId != null && awaitServer) withTimeoutOrNull(SERVER_WAIT_MILLIS) { server.push(quoteId, card) }
        else if (quoteId != null) server.launch(quoteId, card)

        return saved
    }

    /** A failed write keeps the card pending: the next change or the exit tries again. */
    private suspend fun write(block: () -> Unit): Boolean = try {
        media.prepare(block)
        true
    } catch (_: IOException) {
        false
    }
}
