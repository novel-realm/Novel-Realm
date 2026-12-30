package com.novelrealm.mobile.feature.reader.quote.creation

import com.novelrealm.mobile.feature.reader.quote.kept.KeptQuote
import com.novelrealm.mobile.feature.reader.quote.kept.QuoteDestination
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteRange

sealed interface ChapterQuoteAction {
    /** What moves the selection or the card on the page and asks nothing of the server. */
    sealed interface OnPage : ChapterQuoteAction

    data class Select(val range: QuoteRange) : OnPage

    data object Cancel : OnPage

    data class OpenCard(val quote: KeptQuote) : OnPage

    data object CloseCard : OnPage

    /** The card leaves for the destination that was asked of it. */
    data object LeaveCard : OnPage

    data class RequestDestination(val destination: QuoteDestination) : OnPage

    data object Save : ChapterQuoteAction

    data class Remove(val id: Long, val fresh: Boolean) : ChapterQuoteAction

    data class NoticeEnded(val id: String, val undo: Boolean) : ChapterQuoteAction

    data object Leave : ChapterQuoteAction
}
