package com.novelrealm.mobile.feature.reader.quote.creation

import com.novelrealm.mobile.core.data.anchor.AnchorRepository
import com.novelrealm.mobile.core.data.anchor.FakeAnnotationAnchorApi
import com.novelrealm.mobile.core.data.passage.FakeQuoteApi
import com.novelrealm.mobile.core.data.passage.QuoteRepository
import com.novelrealm.mobile.core.data.passage.quote
import com.novelrealm.mobile.core.data.quotecreation.QuoteCreations
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteRange
import com.novelrealm.mobile.testing.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ChapterQuoteViewModelCancellationTest {
    @get:Rule val main = MainDispatcherRule()

    @Test
    fun takingBackAQuoteWhileTheChapterIsBusyDoesNotSaveItLater() = runTest {
        val saved = mutableListOf<Long>()
        val api = FakeQuoteApi().apply {
            onCreate = { chapter, request ->
                QuoteCreations.created(request)
                saved += 1L
                quote(1L, 2L, chapter, "Rain")
            }

            onDelete = { saved.remove(it) }
        }

        val quotes = QuoteRepository(api)
        val anchors = AnchorRepository(FakeAnnotationAnchorApi())
        anchors.anchorsOf(7, "Rain")

        val model = ChapterQuoteViewModel(7, quotes, anchors)

        quotes.submissions.chapterWrites.withLock(7L) {
            model.onAction(ChapterQuoteAction.Select(QuoteRange.inBlock(0, 0, 4)))
            model.onAction(ChapterQuoteAction.Save)

            val pending = model.uiState.value.keptQuotes.quotes.single()

            model.onAction(ChapterQuoteAction.Remove(pending.id, fresh = true))
            model.onAction(ChapterQuoteAction.Leave)
        }

        testScheduler.runCurrent()
        assertEquals(emptyList<Long>(), saved)
    }
}
