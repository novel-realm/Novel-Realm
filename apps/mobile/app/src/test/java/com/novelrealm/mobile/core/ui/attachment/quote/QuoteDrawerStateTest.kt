package com.novelrealm.mobile.core.ui.attachment.quote

import com.novelrealm.client.model.NovelQuoteCountResponse
import com.novelrealm.mobile.core.data.passage.quote
import com.novelrealm.mobile.core.data.passage.quotePage
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.attachment.drawer.QuoteUse
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class QuoteDrawerStateTest {
    private val dracula = NovelQuoteCountResponse(8, 15, null, "Dracula")

    @Test
    fun pagingAndFilteringLeavePreviouslyDisplayedQuotesIntact() = runTest {
        val state = QuoteDrawerState(this, QuoteReads({ selection, page ->
            val (id, pages) = if (selection.query.isEmpty()) 1L + page to 2 else 2L to 1

            ApiResult.Success(quotePage(listOf(quote(id, 15, 9)), page, pages.toLong(), pages))
        }, { ApiResult.Success(emptyList()) }, { emptyFlow() }))

        advanceUntilIdle()

        val first = state.quotes
        state.next()
        advanceUntilIdle()

        val both = state.quotes
        state.search("castle")
        advanceUntilIdle()
        state.next()
        advanceUntilIdle()

        assertEquals(listOf(1L), first.map { it.id })
        assertEquals(listOf(1L, 2L), both.map { it.id })
        assertEquals(listOf(2L), state.quotes.map { it.id })
        assertEquals(1, state.nextPage)
    }

    @Test
    fun aFailedSecondPageKeepsTheFirstAndRetryContinuesPastOverlappingEntries() = runTest {
        val requests = mutableListOf<Int>()
        val state = QuoteDrawerState(this, QuoteReads({ _, page ->
            requests += page

            if (requests.size == 2) ApiResult.Error(null, "offline")
            else {
                val ids = when (page) {
                    0 -> 1L..20L
                    1 -> 20L..39L
                    else -> 40L..42L
                }

                ApiResult.Success(quotePage(ids.map { quote(it, 15, 9) }, page, 42, 3))
            }
        }, { ApiResult.Success(emptyList()) }, { emptyFlow() }))

        advanceUntilIdle()
        state.next()
        state.next()
        advanceUntilIdle()

        val failure = state.error
        val kept = state.quotes.size
        state.next()
        advanceUntilIdle()
        state.retry()
        advanceUntilIdle()
        state.next()
        advanceUntilIdle()
        state.next()
        advanceUntilIdle()

        assertNotNull(failure)
        assertEquals(20, kept)
        assertEquals(listOf(0, 1, 1, 2), requests)
        assertEquals((1L..42L).toList(), state.quotes.map { it.id })
        assertNull(state.error)
        assertFalse(state.loading)
    }

    @Test
    fun selectedNovelsReplaceTheResultsImmediatelyAndResetKeepsTheWords() = runTest {
        val requests = mutableListOf<Pair<QuoteSelection, Int>>()
        val state = QuoteDrawerState(this, QuoteReads({ filter, page ->
            requests += filter to page
            ApiResult.Success(quotePage(listOf(quote(1L + page, 15, 9)), page, 2, 2))
        }, { ApiResult.Success(emptyList()) }, { emptyFlow() }))

        advanceUntilIdle()
        state.next()
        advanceUntilIdle()
        state.search("a")
        state.search("air")
        advanceUntilIdle()
        state.toggle(15)
        runCurrent()
        state.toggle(3)
        advanceUntilIdle()
        state.toggle(15)
        advanceUntilIdle()
        state.reset()
        advanceUntilIdle()

        assertEquals(listOf(0, 1, 0, 0, 0, 0, 0), requests.map { it.second })
        assertEquals(QuoteSelection(), requests.first().first)
        assertEquals(listOf(setOf(15L), setOf(15L, 3L), setOf(3L)), requests.takeLast(4).dropLast(1)
            .map { it.first.novels })
        assertEquals(QuoteSelection("air"), requests.last().first)
        assertEquals(listOf(1L), state.quotes.map { it.id })
    }

    @Test
    fun aLateResponseCannotAppendToADifferentSearch() = runTest {
        val state = QuoteDrawerState(this, QuoteReads({ filter, page ->
            if (filter.query.isEmpty()) withContext(NonCancellable) { delay(1_000) }

            val id = if (filter.query.isEmpty()) 1L else 2L

            ApiResult.Success(quotePage(listOf(quote(id, 15, 9)), page, 1, 1))
        }, { ApiResult.Success(emptyList()) }, { emptyFlow() }))

        runCurrent()
        state.search("newer")
        advanceUntilIdle()

        assertEquals(listOf(2L), state.quotes.map { it.id })
        assertEquals(1, state.nextPage)
    }

    @Test
    fun theNovelsOfTheFilterRetryIndependentlyOfTheCardsAndLoadOnlyOnce() = runTest {
        var calls = 0
        val state = QuoteDrawerState(this, QuoteReads({ _, _ ->
            ApiResult.Success(quotePage(listOf(quote(1, 15, 9)), 0, 1, 1))
        }, {
            if (++calls == 1) ApiResult.Error(null, "offline") else ApiResult.Success(listOf(dracula))
        }, { emptyFlow() }))

        state.filters()
        state.filters()
        advanceUntilIdle()

        val failure = state.countError
        state.filters()
        advanceUntilIdle()
        state.filters()
        advanceUntilIdle()

        assertNotNull(failure)
        assertNull(state.countError)
        assertEquals(listOf(dracula), state.novels)
        assertEquals(2, calls)
        assertEquals(1L, state.quotes.single().id)
    }

    @Test
    fun aPublishedQuoteIsNotPublishedAgainButStillOpensAndGoesInAMessage() {
        val saved = quote(1, 15, 9)
        val published = saved.copy(publishedPostId = 87)

        assertEquals(listOf(QuoteUse.SEND, QuoteUse.OPEN), QuoteUse.entries.filter { it.accepts(published) })
        assertEquals(QuoteUse.entries, QuoteUse.entries.filter { it.accepts(saved) })
    }
}
