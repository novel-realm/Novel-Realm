package com.novelrealm.mobile.feature.reader.quote.collection

sealed interface QuoteCollectionAction {
    /** Finds the chapter [quoteId] was taken from, when the one shown does not hold it. */
    data class Locate(val quoteId: Long) : QuoteCollectionAction

    data object Cancel : QuoteCollectionAction

    data object ChapterOpened : QuoteCollectionAction

    data object FailureShown : QuoteCollectionAction
}
