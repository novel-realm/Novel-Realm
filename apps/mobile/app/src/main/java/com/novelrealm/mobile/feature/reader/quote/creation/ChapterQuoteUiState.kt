package com.novelrealm.mobile.feature.reader.quote.creation

import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.noticequeue.PendingCommit
import com.novelrealm.mobile.feature.reader.quote.kept.KeptQuote
import com.novelrealm.mobile.feature.reader.quote.kept.KeptQuotes
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteRange

data class ChapterQuoteUiState(
    val selection: QuoteRange? = null,
    val error: UiText? = null,
    val removals: List<PendingCommit<KeptQuote>> = emptyList(),
    val failure: NrNotice? = null,
    val keptQuotes: KeptQuotes = KeptQuotes(),
) {
    /** The card of [quote] takes the place of the selection. */
    internal fun withCard(quote: KeptQuote, fresh: Boolean): ChapterQuoteUiState =
        copy(selection = null, error = null, keptQuotes = keptQuotes.withCard(quote, fresh))
}

internal fun ChapterQuoteUiState.after(action: ChapterQuoteAction.OnPage): ChapterQuoteUiState = when (action) {
    is ChapterQuoteAction.Select ->
        copy(selection = action.range, error = null, keptQuotes = keptQuotes.withoutCard())
    ChapterQuoteAction.Cancel -> copy(selection = null, error = null)
    is ChapterQuoteAction.OpenCard -> withCard(action.quote, fresh = false)
    ChapterQuoteAction.CloseCard -> copy(keptQuotes = keptQuotes.withoutCard())
    ChapterQuoteAction.LeaveCard -> copy(keptQuotes = keptQuotes.onCard { departed() })
    is ChapterQuoteAction.RequestDestination -> copy(keptQuotes = keptQuotes.onCard { boundFor(action.destination) })
}

internal data class QuoteChapter(val id: Long, val blocks: List<String>, val language: String = "")
