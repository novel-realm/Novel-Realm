package com.novelrealm.mobile.feature.profile.quotes.grid

import com.novelrealm.mobile.core.data.passage.QuoteRepository
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.core.ui.noticequeue.ImmediateGesture
import com.novelrealm.mobile.core.ui.noticequeue.ImmediateGestures
import com.novelrealm.mobile.feature.profile.quotes.panel.QuoteTile
import kotlinx.coroutines.CoroutineScope

/** The spoiler marks the owner sets from the grid: the tiles of a quote change at once, and back on a failure. */
internal class QuoteSpoilers(
    scope: CoroutineScope,
    private val quotes: QuoteRepository,
    private val grid: QuoteGrid,
) {
    private val marks = ImmediateGestures<Long>(scope)

    /** The owner marks a quote as a spoiler, or takes the mark back. */
    fun mark(tile: QuoteTile, spoiler: Boolean) {
        val quote = tile.quoteId ?: return

        marks.run(quote, ImmediateGesture(
            show = { marked(quote, spoiler) },
            undo = { refusal ->
                marked(quote, !spoiler)
                grid.change { it.copy(message = refusal.toUiText()) }
            },
            send = { quotes.markSpoiler(quote, spoiler) },
        ))
    }

    private fun marked(quote: Long, spoiler: Boolean) {
        val mark = { tile: QuoteTile -> if (tile.quoteId == quote) tile.copy(spoiler = spoiler) else tile }

        grid.saved.change { items -> items.map(mark) }
        grid.published.change { items -> items.map(mark) }
        grid.change { it.copy(pinned = it.pinned?.let(mark)) }
    }
}
