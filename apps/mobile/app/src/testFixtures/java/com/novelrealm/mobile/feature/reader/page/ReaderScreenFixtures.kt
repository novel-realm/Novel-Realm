package com.novelrealm.mobile.feature.reader.page

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import com.novelrealm.mobile.feature.reader.quote.creation.ChapterQuoteAction
import com.novelrealm.mobile.feature.reader.quote.creation.ChapterQuoteUiState
import com.novelrealm.mobile.feature.reader.quote.creation.after
import com.novelrealm.mobile.feature.reader.quote.kept.KeptQuote
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteSelectionState
import com.novelrealm.mobile.feature.reader.swipe.ChapterSwipeState

private const val CHAPTER_ID = 7L

internal fun chapterQuotes(): MutableState<ChapterQuoteUiState> = mutableStateOf(ChapterQuoteUiState())

/** The quotes the phone or the server now holds for the chapter. */
internal fun MutableState<ChapterQuoteUiState>.place(vararg placed: KeptQuote) {
    value = value.copy(keptQuotes = value.keptQuotes.withPlaced(placed.asList()))
}

/** The selection and the [quotes] of a chapter of [blocks], which answer to what the member does on its page. */
internal fun quoteSelection(blocks: List<String>, quotes: MutableState<ChapterQuoteUiState> = chapterQuotes()) =
    QuoteSelectionState(blocks, quotes) { action ->
        if (action is ChapterQuoteAction.OnPage) quotes.value = quotes.value.after(action)
    }

internal fun screenState(blocks: List<String>, quotes: MutableState<ChapterQuoteUiState> = chapterQuotes()) =
    ReaderScreenState(
        keys = ChapterKeys(CHAPTER_ID),
        quote = quoteSelection(blocks, quotes),
        chrome = ReaderChromeState(),
        page = ChapterList(LazyListState(), blocks),
        swipe = ChapterSwipeState(thresholdPx = 100f, maxTravelPx = 200f),
        focus = PassageFocus(),
    )
