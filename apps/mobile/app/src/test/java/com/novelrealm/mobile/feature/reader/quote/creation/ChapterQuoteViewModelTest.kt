package com.novelrealm.mobile.feature.reader.quote.creation

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import androidx.lifecycle.viewModelScope
import app.cash.turbine.test
import com.novelrealm.client.model.CreateQuoteRequest
import com.novelrealm.mobile.core.data.anchor.AnchorRepository
import com.novelrealm.mobile.core.data.anchor.FakeAnnotationAnchorApi
import com.novelrealm.mobile.core.data.passage.FakeQuoteApi
import com.novelrealm.mobile.core.data.passage.QuoteRepository
import com.novelrealm.mobile.core.data.passage.quote
import com.novelrealm.mobile.core.data.quotecreation.QuoteCreations
import com.novelrealm.mobile.feature.reader.quote.kept.KeptQuote
import com.novelrealm.mobile.feature.reader.quote.kept.KeptQuotes
import com.novelrealm.mobile.feature.reader.quote.selection.QuotePosition
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteRange
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.unusedApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import java.io.IOException

private const val CHAPTER_ID = 7L
private const val BLOCK_INDEX = 3
private val WORD = QuoteRange.inBlock(BLOCK_INDEX, 3, 11)
private val SPAN = QuoteRange(WORD.start, QuotePosition(BLOCK_INDEX + 2, 4))
private val TEXT = listOf("Zero.", "One.", "Two.", "Il pleuvait sur la mer.", "Four.", "Five.").joinToString("\n")
private val OFFLINE_MESSAGE = UiText.Resource(R.string.error_network_unreachable_message)

class ChapterQuoteViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val requests = mutableListOf<CreateQuoteRequest>()
    private val deleted = mutableListOf<Long>()
    private var created = true
    private var failure: Exception? = null
    private var gate: CompletableDeferred<Unit>? = null

    private val quoteApi = FakeQuoteApi().apply {
        onCreate = { chapterId, body ->
            requests += body
            gate?.await()
            failure?.let { throw it }

            if (created) QuoteCreations.created(body)

            quote(id = 1L, novelId = 1L, chapterId = chapterId, quotedText = body.text.orEmpty())
        }

        onDelete = { deleted += it }
    }

    private val anchors = AnchorRepository(FakeAnnotationAnchorApi())
    private val quotes = QuoteRepository(quoteApi, unusedApi())
    private val viewModel by lazy { ChapterQuoteViewModel(CHAPTER_ID, quotes, anchors) }

    private val emptyState = ChapterQuoteUiState()
    private val chapter get() = viewModel.uiState.value.keptQuotes
    private val besideTheQuotes get() = viewModel.uiState.value.copy(keptQuotes = KeptQuotes())

    @Test
    fun selectingAWordAndCancellingClearsTheRange() = runTest {
        viewModel.uiState.test {
            assertEquals(emptyState, awaitItem())

            viewModel.onAction(ChapterQuoteAction.Select(WORD))
            assertEquals(emptyState.copy(selection = WORD), awaitItem())

            viewModel.onAction(ChapterQuoteAction.Cancel)
            assertEquals(emptyState, awaitItem())
        }
    }

    @Test
    fun savingWithoutASelectionLeavesTheStateUnchanged() = runTest {
        viewModel.uiState.test {
            assertEquals(emptyState, awaitItem())

            viewModel.onAction(ChapterQuoteAction.Save)
            expectNoEvents()
        }

        assertEquals(emptyList<CreateQuoteRequest>(), requests)
    }

    @Test
    fun savingASingleWordUsesItsAnchorAndOffersSilentCancellation() = runTest {
        val hashed = anchors.anchorsOf(CHAPTER_ID, TEXT)
        viewModel.onAction(ChapterQuoteAction.Select(WORD))
        viewModel.onAction(ChapterQuoteAction.Save)

        val request = requests.single()
        assertEquals("pleuvait", request.text)
        assertEquals(hashed.anchorAt(BLOCK_INDEX).textHash, request.textHash)
        assertEquals(hashed.anchorAt(BLOCK_INDEX).nextHash, request.nextHash)
        assertEquals(WORD, chapter.card?.quote?.range)
        assertEquals(true, chapter.card?.fresh)
        assertEquals(emptyState, besideTheQuotes)

        viewModel.onAction(ChapterQuoteAction.Remove(1L, fresh = true))
        viewModel.onAction(ChapterQuoteAction.Remove(1L, fresh = true))

        assertEquals(listOf(1L), deleted)
        assertEquals(emptyList<KeptQuote>(), chapter.quotes)
        assertEquals(emptyState, besideTheQuotes)
    }

    @Test
    fun theSpacesAroundTheWordsAreLeftOutAndNeverMakeASecondQuote() = runTest {
        val spaced = QuoteRange.inBlock(BLOCK_INDEX, WORD.start.offset - 1, WORD.end.offset + 1)
        anchors.anchorsOf(CHAPTER_ID, TEXT)

        for (selection in listOf(spaced, spaced.copy(end = WORD.end), WORD)) {
            viewModel.onAction(ChapterQuoteAction.Select(selection))
            viewModel.onAction(ChapterQuoteAction.Save)
        }

        assertEquals(WORD.start.offset to WORD.end.offset, requests.single().run { startOffset to endOffset })
        assertEquals(WORD, chapter.quotes.single().range)
        assertEquals(false, chapter.card?.fresh)
    }

    @Test
    fun aFailedSaveKeepsTheSelectionForRetry() = runTest {
        anchors.anchorsOf(CHAPTER_ID, TEXT)
        failure = IOException()
        viewModel.onAction(ChapterQuoteAction.Select(WORD))

        viewModel.onAction(ChapterQuoteAction.Save)

        assertEquals(emptyState.copy(selection = WORD, error = OFFLINE_MESSAGE), besideTheQuotes)
        assertNull(chapter.card)
        assertEquals(emptyList<KeptQuote>(), chapter.quotes)
    }

    @Test
    fun cancellingBeforeTheAnswerDeletesOnlyOnceEvenAfterLeaving() = runTest {
        val answer = startSaving()
        val draft = requireNotNull(chapter.card?.quote)
        assertEquals("pleuvait", draft.text)
        assertEquals(true, chapter.card?.fresh)

        viewModel.onAction(ChapterQuoteAction.Save)
        viewModel.onAction(ChapterQuoteAction.Remove(draft.id, fresh = true))
        assertNull(chapter.card)
        assertEquals(emptyList<KeptQuote>(), chapter.quotes)

        viewModel.onAction(ChapterQuoteAction.Leave)
        answer.complete(Unit)

        assertEquals(1, requests.size)
        assertEquals(listOf(1L), deleted)
        assertEquals(emptyState, viewModel.uiState.value)
    }

    @Test
    fun cancellingASaveThatNeverGetsItsAnswerStillDeletesTheQuoteItMade() = runTest {
        val answer = startSaving()
        val draft = chapter.quotes.single()
        failure = IOException()
        viewModel.onAction(ChapterQuoteAction.Remove(draft.id, fresh = true))
        answer.complete(Unit)
        assertEquals(emptyState, besideTheQuotes)
        failure = null

        viewModel.followQuotes()

        assertEquals(1, quoteApi.keys.distinct().size)
        assertEquals(listOf(1L), deleted)
        assertEquals(emptyList<KeptQuote>(), chapter.quotes)
    }

    @Test
    fun aSaveThatFailsOnceTheReaderLeftGoesAgainBeforeTheirQuotesAreRead() = runTest {
        val answer = startSaving()
        failure = IOException()
        viewModel.viewModelScope.cancel()
        answer.complete(Unit)
        failure = null

        quotes.counts()
        quotes.counts()

        assertEquals(2, requests.size)
        assertEquals(1, quoteApi.keys.distinct().size)
        assertEquals(emptyList<Long>(), deleted)
    }

    @Test
    fun aMultiParagraphSelectionSendsTheEndingParagraphAndItsOwnOffset() = runTest {
        val hashed = anchors.anchorsOf(CHAPTER_ID, TEXT)
        viewModel.onAction(ChapterQuoteAction.Select(SPAN))
        viewModel.onAction(ChapterQuoteAction.Save)

        val request = requests.single()
        assertEquals(SPAN.end.block, request.endBlockIndex)
        assertEquals(SPAN.end.offset, request.endOffset)
        assertEquals(hashed.rangeHashOf(BLOCK_INDEX, SPAN.end.block), request.rangeHash)
        assertEquals(listOf("pleuvait sur la mer.", "Four.", "Five").joinToString("\n\n"), request.text)
    }

    @Test
    fun aLateAnswerLeavesANewerSelectionInPlace() = runTest {
        val answer = startSaving()
        viewModel.onAction(ChapterQuoteAction.Select(SPAN))
        answer.complete(Unit)

        assertEquals(SPAN, viewModel.uiState.value.selection)
        assertNull(chapter.card)
        assertEquals(WORD, chapter.quotes.single().range)
    }

    @Test
    fun cancellingAnUnrecognisedOlderQuoteBeforeItsReplyNeverDeletesIt() = runTest {
        created = false

        val answer = startSaving()
        val draft = chapter.quotes.single()
        viewModel.onAction(ChapterQuoteAction.Remove(draft.id, fresh = true))

        answer.complete(Unit)

        assertEquals(emptyList<Long>(), deleted)
        assertNull(chapter.card)
        assertEquals(1L, chapter.quotes.single().id)
    }

    @Test
    fun theServerRecognisingTheRangeSwitchesTheCardToDelete() = runTest {
        created = false

        val answer = startSaving()
        answer.complete(Unit)

        assertEquals(false, chapter.card?.fresh)
        assertEquals(1L, chapter.card?.quote?.id)
        viewModel.onAction(ChapterQuoteAction.Remove(1L, fresh = true))
        assertEquals(emptyList<Long>(), deleted)
    }

    @Test
    fun withoutAChapterAnchorNoQuoteGoesToTheServer() = runTest {
        viewModel.onAction(ChapterQuoteAction.Select(WORD))
        viewModel.onAction(ChapterQuoteAction.Save)

        assertEquals(emptyList<CreateQuoteRequest>(), requests)
        assertEquals(WORD, viewModel.uiState.value.selection)
        assertEquals(UiText.Resource(R.string.reader_community_off_message), viewModel.uiState.value.error)
    }

    private suspend fun startSaving(): CompletableDeferred<Unit> {
        anchors.anchorsOf(CHAPTER_ID, TEXT)

        val answer = CompletableDeferred<Unit>()
        gate = answer
        viewModel.onAction(ChapterQuoteAction.Select(WORD))
        viewModel.onAction(ChapterQuoteAction.Save)

        return answer
    }
}
