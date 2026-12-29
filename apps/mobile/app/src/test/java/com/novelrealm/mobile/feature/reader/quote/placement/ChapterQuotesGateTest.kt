package com.novelrealm.mobile.feature.reader.quote.placement

import com.novelrealm.client.model.ChapterQuoteResponse
import com.novelrealm.mobile.core.data.anchor.AnchorRepository
import com.novelrealm.mobile.core.data.anchor.FakeAnnotationAnchorApi
import com.novelrealm.mobile.core.data.anchor.blockHash
import com.novelrealm.mobile.core.data.passage.FakeQuoteApi
import com.novelrealm.mobile.core.data.passage.QuoteRepository
import com.novelrealm.mobile.core.data.passage.quote
import com.novelrealm.mobile.feature.reader.quote.creation.ChapterQuoteViewModel
import com.novelrealm.mobile.feature.reader.quote.kept.KeptQuote
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteRange
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.unusedApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

private const val CHAPTER = 27L

class ChapterQuotesGateTest {
    @get:Rule val main = MainDispatcherRule()
    private val anchors = AnchorRepository(FakeAnnotationAnchorApi(), main.dispatcher)
    private val api = FakeQuoteApi()
    private val viewModel by lazy {
        ChapterQuoteViewModel(CHAPTER, QuoteRepository(api, unusedApi()), anchors)
    }

    @Test
    fun onlyQuotesThatStillHaveTheirWordsReachTheCardInReadingOrder() = runTest {
        val words = "The blue sea"
        val kept = quote(5, 1, CHAPTER, "blue").copy(publishedPostId = 8L)
        val row = ChapterQuoteResponse(blockIndex = 0, textHash = blockHash(words), startOffset = 4, endOffset = 8,
            quote = kept, prevHash = null, nextHash = null, endBlockIndex = null, rangeHash = null)
        val missing = row.copy(quote = kept.copy(id = 6L, quotedText = "red"))
        val first = row.copy(quote = kept.copy(id = 7L, quotedText = "The"), startOffset = 0, endOffset = 3)
        anchors.anchorsOf(CHAPTER, "The ship\nThe   blue sea")
        api.onListInChapter = { listOf(row, missing, first) }

        viewModel.followQuotes()

        assertEquals(listOf(KeptQuote.of(first.quote, QuoteRange.inBlock(1, 0, 3)),
            KeptQuote.of(kept, QuoteRange.inBlock(1, 6, 10))), viewModel.uiState.value.keptQuotes.quotes)
    }
}
