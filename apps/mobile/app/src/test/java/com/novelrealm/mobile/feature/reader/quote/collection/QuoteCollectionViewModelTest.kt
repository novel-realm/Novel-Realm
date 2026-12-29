package com.novelrealm.mobile.feature.reader.quote.collection

import com.novelrealm.client.model.QuoteAnchorResponse
import com.novelrealm.mobile.core.data.anchor.refusal
import com.novelrealm.mobile.core.data.communitybook.quotedChapter
import com.novelrealm.mobile.core.data.passage.FakeQuoteApi
import com.novelrealm.mobile.core.data.passage.QuoteRepository
import com.novelrealm.mobile.core.data.passage.quoteAnchor
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.unusedApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private const val QUOTE = 6L

@OptIn(ExperimentalCoroutinesApi::class)
class QuoteCollectionViewModelTest {

    @get:Rule val main = MainDispatcherRule()

    private val api = FakeQuoteApi()
    private val viewModel = QuoteCollectionViewModel(QuoteRepository(api, unusedApi()))

    @Test
    fun theChapterOfAQuoteOpensOnceFoundAndOnlyOnce() = runTest(main.dispatcher) {
        val answer = CompletableDeferred<QuoteAnchorResponse>()
        val anchor = quoteAnchor(chapterId = 9, blockIndex = 4, textHash = "a1b2")

        api.onAnchor = { answer.await() }
        viewModel.onAction(QuoteCollectionAction.Locate(QUOTE))

        assertTrue(viewModel.uiState.value.locating)

        answer.complete(anchor)

        assertEquals(QuoteCollectionUiState(chapter = anchor.quotedChapter(QUOTE)), viewModel.uiState.value)

        viewModel.onAction(QuoteCollectionAction.ChapterOpened)

        assertEquals(QuoteCollectionUiState(), viewModel.uiState.value)
    }

    @Test
    fun aQuoteDeletedMeanwhileOpensNothingAndSaysWhyOnce() = runTest(main.dispatcher) {
        api.onAnchor = { throw refusal(404, "QUOTE_NOT_FOUND") }
        viewModel.onAction(QuoteCollectionAction.Locate(QUOTE))

        assertNull(viewModel.uiState.value.chapter)
        assertNotNull(viewModel.uiState.value.failure)

        viewModel.onAction(QuoteCollectionAction.FailureShown)

        assertEquals(QuoteCollectionUiState(), viewModel.uiState.value)
    }
}
