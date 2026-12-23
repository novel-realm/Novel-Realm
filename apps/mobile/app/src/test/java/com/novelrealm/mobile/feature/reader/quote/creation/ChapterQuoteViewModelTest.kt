package com.novelrealm.mobile.feature.reader.quote.creation

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import app.cash.turbine.test
import com.novelrealm.client.model.CreateQuoteRequest
import com.novelrealm.mobile.core.data.anchor.AnchorRepository
import com.novelrealm.mobile.core.data.anchor.FakeAnnotationAnchorApi
import com.novelrealm.mobile.core.data.passage.FakeQuoteApi
import com.novelrealm.mobile.core.data.passage.QuoteRepository
import com.novelrealm.mobile.core.data.passage.quote
import com.novelrealm.mobile.feature.reader.quote.selection.QuotePosition
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteRange
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.unusedApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.io.IOException

private const val CHAPTER_ID = 7L
private const val BLOCK_INDEX = 3
private val WORD = QuoteRange.inBlock(BLOCK_INDEX, 3, 11)
private val SPAN = QuoteRange(WORD.start, QuotePosition(BLOCK_INDEX + 2, 4))
private const val START_OFFSET = 3
private const val END_OFFSET = 11
private val TEXT = listOf("Zero.", "One.", "Two.", "Il pleuvait sur la mer.", "Four.").joinToString("\n")
private val OFFLINE_MESSAGE = UiText.Resource(R.string.error_network_unreachable_message)

class ChapterQuoteViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val requests = mutableListOf<CreateQuoteRequest>()
    private val chapterIds = mutableListOf<Long>()
    private var failure: Exception? = null
    private var gate: CompletableDeferred<Unit>? = null

    private val quoteApi = FakeQuoteApi().apply {
        onCreate = { chapterId, body ->
            chapterIds += chapterId
            requests += body
            gate?.await()
            failure?.let { throw it }
            quote(id = 1L, novelId = 1L, chapterId = chapterId)
        }
    }

    private val anchors = AnchorRepository(FakeAnnotationAnchorApi())
    private val viewModel by lazy {
        ChapterQuoteViewModel(CHAPTER_ID, QuoteRepository(quoteApi, unusedApi()), anchors)
    }

    @Test
    fun selectingAWordAndCancellingClearsTheRange() = runTest {
        viewModel.uiState.test {
            assertEquals(ChapterQuoteUiState(), awaitItem())

            viewModel.onAction(ChapterQuoteAction.Select(WORD))
            assertEquals(ChapterQuoteUiState(selection = WORD), awaitItem())

            viewModel.onAction(ChapterQuoteAction.Cancel)
            assertEquals(ChapterQuoteUiState(), awaitItem())
        }
    }

    @Test
    fun savingWithoutASelectionLeavesTheStateUnchanged() = runTest {
        viewModel.uiState.test {
            assertEquals(ChapterQuoteUiState(), awaitItem())

            viewModel.onAction(ChapterQuoteAction.Save)
            expectNoEvents()
        }

        assertEquals(emptyList<CreateQuoteRequest>(), requests)
    }

    @Test
    fun savingASingleWordUsesTheOriginalRequestAndShowsConfirmation() = runTest {
        viewModel.onAction(ChapterQuoteAction.Select(WORD))

        viewModel.onAction(ChapterQuoteAction.Save)

        val request = CreateQuoteRequest(blockIndex = BLOCK_INDEX, endOffset = END_OFFSET, startOffset = START_OFFSET)
        assertEquals(listOf(request), requests)
        assertEquals(listOf(CHAPTER_ID), chapterIds)

        val saved = quote(id = 1L, novelId = 1L, chapterId = CHAPTER_ID)
        val expected = ChapterQuoteUiState(confirmation = UiText.Resource(R.string.reader_quote_saved_message),
            savedQuote = saved)
        assertEquals(expected, viewModel.uiState.value)

        viewModel.onAction(ChapterQuoteAction.ConfirmationShown)
        assertEquals(ChapterQuoteUiState(), viewModel.uiState.value)
    }

    @Test
    fun aQuoteSavedOnceTheReaderHashedTheChapterCarriesTheAnchorOfItsPassage() = runTest {
        val hashed = anchors.anchorsOf(CHAPTER_ID, TEXT)
        viewModel.onAction(ChapterQuoteAction.Select(WORD))

        viewModel.onAction(ChapterQuoteAction.Save)

        val request = requests.single()
        assertEquals("pleuvait", request.text)
        assertEquals(hashed.anchorAt(BLOCK_INDEX).textHash, request.textHash)
        assertEquals(hashed.anchorAt(BLOCK_INDEX).nextHash, request.nextHash)
    }

    @Test
    fun aFailedSaveKeepsTheSelectionForRetry() = runTest {
        failure = IOException()
        viewModel.onAction(ChapterQuoteAction.Select(WORD))

        viewModel.onAction(ChapterQuoteAction.Save)

        val expected = ChapterQuoteUiState(selection = WORD, error = OFFLINE_MESSAGE)
        assertEquals(expected, viewModel.uiState.value)
    }

    @Test
    fun aSaveInProgressIgnoresAnotherSave() = runTest {
        val answer = CompletableDeferred<Unit>()
        gate = answer
        viewModel.onAction(ChapterQuoteAction.Select(WORD))

        viewModel.onAction(ChapterQuoteAction.Save)
        assertEquals(true, viewModel.uiState.value.isSaving)
        viewModel.onAction(ChapterQuoteAction.Save)
        answer.complete(Unit)

        assertEquals(1, requests.size)
    }

    @Test
    fun aMultiParagraphSelectionSendsTheEndingParagraphAndItsOwnOffset() = runTest {
        viewModel.onAction(ChapterQuoteAction.Select(SPAN))
        viewModel.onAction(ChapterQuoteAction.Save)

        val expected = CreateQuoteRequest(
            blockIndex = BLOCK_INDEX,
            startOffset = START_OFFSET,
            endBlockIndex = BLOCK_INDEX + 2,
            endOffset = 4,
        )

        assertEquals(listOf(expected), requests)
    }

    @Test
    fun aLateAnswerLeavesANewerSelectionInPlace() = runTest {
        val answer = CompletableDeferred<Unit>()
        gate = answer
        viewModel.onAction(ChapterQuoteAction.Select(WORD))
        viewModel.onAction(ChapterQuoteAction.Save)
        viewModel.onAction(ChapterQuoteAction.Cancel)
        viewModel.onAction(ChapterQuoteAction.Select(SPAN))
        answer.complete(Unit)

        assertEquals(SPAN, viewModel.uiState.value.selection)
        assertEquals(false, viewModel.uiState.value.isSaving)
    }

    @Test
    fun theQuoteJustSavedIsMarkedAsASpoilerAndBackOnARefusal() = runTest {
        val marks = mutableListOf<Pair<Long, Boolean>>()
        var refuse = false
        quoteApi.onMarkSpoiler = { id, spoiler ->
            marks += id to spoiler

            if (refuse) throw IOException("offline")
        }

        viewModel.onAction(ChapterQuoteAction.Select(WORD))
        viewModel.onAction(ChapterQuoteAction.Save)

        viewModel.onAction(ChapterQuoteAction.ToggleSpoiler)
        assertEquals(true, viewModel.uiState.value.savedQuote?.spoiler)

        refuse = true
        viewModel.onAction(ChapterQuoteAction.ToggleSpoiler)

        assertEquals(true, viewModel.uiState.value.savedQuote?.spoiler)
        assertEquals(UiText.Resource(R.string.error_network_unreachable_message), viewModel.uiState.value.markError)
        assertEquals(listOf(1L to true, 1L to false), marks)

        refuse = false
        viewModel.onAction(ChapterQuoteAction.ToggleSpoiler)

        assertEquals(false, viewModel.uiState.value.savedQuote?.spoiler)
        assertEquals(null, viewModel.uiState.value.markError)
    }

    @Test
    fun aMarkRefusedAfterItsConfirmationEndedIsSaidWithTheQuoteItConcerns() = runTest {
        val refused = CompletableDeferred<Unit>()
        quoteApi.onMarkSpoiler = { _, _ ->
            refused.await()

            throw IOException("offline")
        }

        viewModel.onAction(ChapterQuoteAction.Select(WORD))
        viewModel.onAction(ChapterQuoteAction.Save)
        viewModel.onAction(ChapterQuoteAction.ToggleSpoiler)
        viewModel.onAction(ChapterQuoteAction.ConfirmationShown)
        assertEquals(null, viewModel.uiState.value.said)

        refused.complete(Unit)

        assertEquals(OFFLINE_MESSAGE, viewModel.uiState.value.said)
        assertEquals(1L to false, viewModel.uiState.value.savedQuote?.let { it.id to it.spoiler })

        quoteApi.onMarkSpoiler = { _, _ -> }
        viewModel.onAction(ChapterQuoteAction.ToggleSpoiler)

        assertEquals(UiText.Resource(R.string.reader_quote_saved_message), viewModel.uiState.value.said)
        assertEquals(true, viewModel.uiState.value.savedQuote?.spoiler)
    }
}
