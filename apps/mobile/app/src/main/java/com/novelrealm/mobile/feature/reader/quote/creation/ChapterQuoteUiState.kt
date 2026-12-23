package com.novelrealm.mobile.feature.reader.quote.creation

import com.novelrealm.client.model.QuoteResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteRange

data class ChapterQuoteUiState(
    val selection: QuoteRange? = null,
    val isSaving: Boolean = false,
    val error: UiText? = null,
    val confirmation: UiText? = null,
    val savedQuote: QuoteResponse? = null,
    /** Why the spoiler mark of [savedQuote] went back, said in place of [confirmation]. */
    val markError: UiText? = null,
) {
    val said: UiText? get() = markError ?: confirmation
}

internal fun ChapterQuoteUiState.confirming(quote: QuoteResponse, error: UiText? = null) =
    copy(confirmation = UiText.Resource(R.string.reader_quote_saved_message), savedQuote = quote, markError = error)

internal data class QuoteChapter(val id: Long, val blocks: List<String>)
