package com.novelrealm.mobile.core.data.chapterquotes

import com.novelrealm.mobile.core.data.passage.FakeQuoteApi
import com.novelrealm.mobile.core.data.passage.QuoteRepository
import com.novelrealm.mobile.core.data.passage.chapterQuote
import com.novelrealm.mobile.core.data.passage.quote
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.testing.unusedApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChapterQuoteStorePlacementTest {
    @Test
    fun aPlacementFinishingAfterDeletionCannotPutTheLineBack() = runTest {
        val db = DatabaseFixture.open()
        val api = FakeQuoteApi()
        val store = ChapterQuoteStore(db.handler, { 1L }, Json, flowOf(Unit))
        val quotes = QuoteRepository(api, unusedApi(), store)
        val row = chapterQuote(quote(31, 1, 12, "sea"), 0, "The blue sea")
        val placing = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        val shown = mutableListOf<List<Long>>()
        api.onListInChapter = { listOf(row) }

        backgroundScope.launch {
            quotes.inChapter(12) { rows ->
                if (rows.isNotEmpty()) {
                    placing.complete(Unit)
                    finish.await()
                }

                rows.map { it.quote.id }
            }.collect { shown += it }
        }

        runCurrent()
        assertTrue(placing.isCompleted)

        quotes.delete(row.quote.id)
        finish.complete(Unit)
        runCurrent()

        assertEquals(listOf(emptyList<Long>()), shown)
    }
}
